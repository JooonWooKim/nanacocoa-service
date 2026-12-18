import json
import subprocess
import tempfile
import unittest
from pathlib import Path

from test_payment_acceptance_check import AMOUNT, ORDER, manifest as payment_manifest
from test_public_path_check import (
    MARKER as PUBLIC_MARKER,
    ORDER_INTAKE, PATHS, PAYMENT_STATUS, POLICIES, PRODUCT, PublicPathFixture,
)
from test_release_preflight import COMMAND, COMMIT, IDS, manifest as release_manifest
from test_shipping_acceptance_check import manifest as shipping_manifest


TARGET = "production"
OTHER_COMMIT = "34" * 20
OTHER_TARGET = "second-production"
OTHER_ORDER = "ev-fedcba9876543210"
MARKER = "private-bundle-input"
BASELINE_ID = "ev-1111111111111111"


def bundle():
    payment, shipping = payment_manifest(), shipping_manifest()
    for record in (payment, payment["app"], payment["provider"], payment["buyer"],
                   shipping, shipping["operation"], shipping["buyer"]):
        record["targetEnvironment"] = TARGET
    return {"preflight": release_manifest(), "payment": payment, "shipping": shipping}


class FirstSalePreflightTest(PublicPathFixture, unittest.TestCase):
    def invoke(self, documents, code, *, candidate=COMMIT, target=TARGET, extra=()):
        with tempfile.TemporaryDirectory() as temporary:
            args = [str(COMMAND), "first-sale-preflight"]
            for name, document in documents.items():
                path = Path(temporary) / f"{MARKER}-{name}.json"
                if document is not None:
                    path.write_text(document if isinstance(document, str) else json.dumps(document), encoding="utf-8")
                args.extend([f"--{name}", str(path)])
            if candidate is not None:
                args.extend(["--candidate", candidate])
            if target is not None:
                args.extend(["--target", target])
            result = subprocess.run([*args, *extra], capture_output=True, text=True, timeout=45)
        self.assertEqual(result.stderr, "")
        for value in (MARKER, temporary, COMMIT, OTHER_COMMIT, TARGET, OTHER_TARGET, ORDER, OTHER_ORDER,
                      str(AMOUNT), "release-operator", "13:00:00", "ev-0000000000000001", BASELINE_ID, PUBLIC_MARKER):
            self.assertNotIn(value, result.stdout)
        if hasattr(self, "origin"):
            self.assertNotIn(self.origin, result.stdout)
        self.assertEqual(result.returncode, code, result.stdout)
        report = json.loads(result.stdout)
        self.assertEqual(set(report), {"schemaVersion", "result", "exitCode", "checks"})
        self.assertEqual(report["schemaVersion"], 1)
        self.assertEqual(report["exitCode"], code)
        self.assertEqual(report["result"], ("REVIEWABLE", "FAIL", "BLOCKED")[code])
        self.assertTrue(all(set(check) == {"id", "status", "reason"} for check in report["checks"]))
        checks = {check["id"]: (check["status"], check["reason"]) for check in report["checks"]}
        self.assertEqual(len(checks), len(report["checks"]))
        return checks

    def test_all_checks_pass_in_fixed_order_for_same_candidate_target_and_order(self):
        documents = bundle()
        documents["preflight"]["checks"].reverse()
        checks = self.invoke(documents, 0)
        self.assertEqual(list(checks), [
            "RELEASE_IDENTITY", "ORDER_REFERENCE", "PREFLIGHT", *(f"PREFLIGHT_{name}" for name in IDS),
            "PAYMENT_IDENTITY", "PAYMENT_APPROVAL", "PAYMENT_REFUND", "PAYMENT_BUYER",
            "SHIPPING_IDENTITY", "SHIPPING_SHIPMENT", "SHIPPING_DELIVERY", "SHIPPING_NOTICE",
        ])
        self.assertTrue(all(status == "PASS" for status, _ in checks.values()))

    def test_two_individually_passing_reports_for_different_orders_fail(self):
        documents = bundle()
        shipment = documents["shipping"]
        for record in (shipment, shipment["operation"], shipment["buyer"]):
            record["orderRef"] = OTHER_ORDER
        checks = self.invoke(documents, 1)
        self.assertEqual(checks["ORDER_REFERENCE"], ("FAIL", "ORDER_REFERENCE_MISMATCH"))
        self.assertTrue(all(status == "PASS" for key, (status, _) in checks.items()
                            if key.startswith(("PAYMENT_", "SHIPPING_"))))

    def test_internally_consistent_preflight_for_wrong_candidate_or_target_fails(self):
        for field, value, reason in (
            ("candidateCommit", OTHER_COMMIT, "CANDIDATE_MISMATCH"),
            ("targetEnvironment", OTHER_TARGET, "ENVIRONMENT_MISMATCH"),
        ):
            with self.subTest(field=field):
                documents = bundle()
                release = documents["preflight"]
                release[field] = value
                for row in release["checks"]:
                    if field == "candidateCommit":
                        row[field] = value
                    elif row["environment"] == TARGET:
                        row["environment"] = value
                checks = self.invoke(documents, 1)
                self.assertEqual(checks["PREFLIGHT"], ("PASS", "CHECKS_SATISFIED"))
                self.assertEqual(checks["RELEASE_IDENTITY"], ("FAIL", reason))

    def test_mismatch_remains_failure_when_another_input_or_cli_flag_is_missing(self):
        documents = bundle()
        del documents["shipping"]
        documents["preflight"]["targetEnvironment"] = OTHER_TARGET
        for row in documents["preflight"]["checks"]:
            if row["environment"] == TARGET:
                row["environment"] = OTHER_TARGET
        checks = self.invoke(documents, 1, target=None)
        self.assertEqual(checks["RELEASE_IDENTITY"], ("FAIL", "ENVIRONMENT_MISMATCH"))
        self.assertEqual(checks["SHIPPING_INPUT"], ("BLOCKED", "MISSING_INPUT"))

    def test_missing_file_and_missing_order_reference_block(self):
        documents = bundle()
        documents["shipping"] = None
        checks = self.invoke(documents, 2)
        self.assertEqual(checks["SHIPPING_INPUT"], ("BLOCKED", "INPUT_NOT_FOUND"))
        self.assertEqual(checks["ORDER_REFERENCE"], ("BLOCKED", "ORDER_REFERENCE_MISSING"))
        documents = bundle()
        del documents["payment"]["orderRef"]
        checks = self.invoke(documents, 2)
        self.assertEqual(checks["ORDER_REFERENCE"], ("BLOCKED", "ORDER_REFERENCE_MISSING"))
        self.assertEqual(checks["PAYMENT_IDENTITY"], ("BLOCKED", "IDENTITY_MISSING"))

    def test_baseline_approval_remains_required_and_distinct(self):
        documents = bundle()
        quality = documents["preflight"]["checks"][0]
        quality["status"] = "BASELINED"
        self.assertEqual(self.invoke(documents, 2)["PREFLIGHT_QUALITY"], ("BLOCKED", "MISSING_BASELINE_APPROVAL"))
        quality["baselineApproval"] = {
            "role": "release-lead", "verifiedAt": "2026-11-26T04:00:00Z", "evidenceId": quality["evidenceId"],
        }
        self.assertEqual(self.invoke(documents, 1)["PREFLIGHT_QUALITY"],
                         ("FAIL", "BASELINE_APPROVAL_REUSES_EVIDENCE"))
        quality["baselineApproval"]["evidenceId"] = BASELINE_ID
        self.assertEqual(self.invoke(documents, 0)["PREFLIGHT_QUALITY"], ("BASELINED", "BASELINE_APPROVED"))

    def test_existing_fail_and_pending_checks_keep_their_reasons(self):
        documents = bundle()
        documents["payment"]["provider"]["refund"]["status"] = "PENDING"
        documents["preflight"]["checks"][-1]["status"] = "SKIPPED"
        checks = self.invoke(documents, 2)
        self.assertEqual(checks["PAYMENT_REFUND"], ("BLOCKED", "TRANSACTION_PENDING"))
        self.assertEqual(checks["PREFLIGHT_ROLLOUT"], ("SKIPPED", "EVIDENCE_SKIPPED"))
        documents["shipping"]["buyer"]["shipmentNoticeLinked"] = False
        self.assertEqual(self.invoke(documents, 1)["SHIPPING_NOTICE"], ("FAIL", "SHIPMENT_NOTICE_MISMATCH"))

    def test_missing_preflight_identity_does_not_hide_wrong_candidate_on_a_row(self):
        documents = bundle()
        del documents["preflight"]["candidateCommit"]
        documents["preflight"]["checks"][0]["candidateCommit"] = OTHER_COMMIT
        checks = self.invoke(documents, 1)
        self.assertEqual(checks["RELEASE_IDENTITY"], ("BLOCKED", "IDENTITY_MISSING"))
        self.assertEqual(checks["PREFLIGHT_QUALITY"], ("FAIL", "CANDIDATE_MISMATCH"))

    def test_new_command_still_validates_each_input_and_rejects_ambiguous_json(self):
        for name in ("preflight", "payment", "shipping"):
            with self.subTest(input=name):
                documents = bundle()
                documents[name]["unexpected"] = MARKER
                check_id = "PREFLIGHT" if name == "preflight" else f"{name.upper()}_INPUT"
                self.assertEqual(self.invoke(documents, 1)[check_id], ("FAIL", "INVALID_FIELDS"))
        documents = bundle()
        documents["payment"] = '{"orderRef":"' + MARKER + '","orderRef":null}'
        self.assertEqual(self.invoke(documents, 1)["PAYMENT_INPUT"], ("FAIL", "DUPLICATE_JSON_KEY"))
        documents["payment"] = " " * (64 * 1024 + 1)
        self.assertEqual(self.invoke(documents, 1)["PAYMENT_INPUT"], ("FAIL", "INPUT_TOO_LARGE"))

    def test_missing_arguments_block_and_unknown_or_duplicate_flags_fail(self):
        self.assertEqual(self.invoke({}, 2, candidate=None, target=None)["PREFLIGHT"], ("BLOCKED", "MISSING_INPUT"))
        self.assertEqual(self.invoke(bundle(), 2, candidate=None)["RELEASE_IDENTITY"], ("BLOCKED", "IDENTITY_MISSING"))
        for flag in ("--unknown", "--candidate"):
            with self.subTest(flag=flag):
                self.assertEqual(self.invoke({}, 1, extra=(flag, MARKER))["INPUT"], ("FAIL", "INVALID_ARGUMENTS"))

    def public_options(self):
        return ("--public-origin", self.origin, "--public-product-id", "42", "--public-policy-revision", "4")

    def test_live_public_paths_pass_with_seven_anonymous_reads(self):
        self.start_public_site()
        checks = self.invoke(bundle(), 0, extra=self.public_options())
        self.assertEqual(checks["PUBLIC_PATH"], ("PASS", "CHECKS_SATISFIED"))
        self.assertEqual(self.requests, [("GET", path, None, None) for path in [*PATHS, ORDER_INTAKE, PAYMENT_STATUS]])
        self.assertEqual(sum(key.startswith("PUBLIC_PATH_") for key in checks), 7)

    def test_partial_and_invalid_public_inputs_do_not_make_requests(self):
        self.start_public_site()
        self.assertNotIn("PUBLIC_PATH", self.invoke(bundle(), 0))
        checks = self.invoke(bundle(), 2, extra=self.public_options()[:-2])
        self.assertEqual(checks["PUBLIC_PATH"], ("BLOCKED", "EXPECTATIONS_MISSING"))
        for args, reason in (
            ((*self.public_options()[:-1], "0"), "INVALID_EXPECTATION"),
            (("--public-product-id", "not-a-number"), "INVALID_EXPECTATION"),
            (("--public-origin", self.origin + "/private"), "INVALID_ORIGIN"),
            (("--public-origin", "http://public.example.test"), "HTTPS_REQUIRED"),
        ):
            with self.subTest(reason=reason):
                checks = self.invoke(bundle(), 1, extra=args)
                self.assertEqual(checks["PUBLIC_PATH"], ("FAIL", reason))
        self.assertEqual(self.requests, [])

    def test_sale_signup_intake_and_payment_mismatches_fail_with_missing_evidence(self):
        self.start_public_site()
        self.reply(PRODUCT, {"data": {**self.product, "availability": "SOLD_OUT"}})
        self.reply(POLICIES, {"data": {**self.policy, "signupReady": False}})
        self.reply(ORDER_INTAKE, {"data": {"acceptingNewOrders": False}})
        self.reply(PAYMENT_STATUS, {"data": {"paymentConfigured": False}})
        documents = bundle()
        del documents["shipping"]
        checks = self.invoke(documents, 1, extra=self.public_options())
        self.assertEqual(checks["SHIPPING_INPUT"], ("BLOCKED", "MISSING_INPUT"))
        self.assertEqual(checks["PUBLIC_PATH"], ("FAIL", "CHECKS_FAILED"))
        self.assertEqual(checks["PUBLIC_PATH_PRODUCT_DETAIL"], ("FAIL", "AVAILABILITY_MISMATCH"))
        self.assertEqual(checks["PUBLIC_PATH_POLICY_CATALOG"], ("FAIL", "SIGNUP_STATE_MISMATCH"))
        self.assertEqual(checks["PUBLIC_PATH_ORDER_INTAKE"], ("FAIL", "ORDER_INTAKE_STATE_MISMATCH"))
        self.assertEqual(checks["PUBLIC_PATH_PAYMENT_CONFIGURATION"], ("FAIL", "PAYMENT_CONFIGURATION_MISMATCH"))
        checks = self.invoke(documents, 1, extra=(*self.public_options()[:-1], "5"))
        self.assertEqual(checks["PUBLIC_PATH_POLICY_CATALOG"], ("FAIL", "POLICY_REVISION_MISMATCH"))

    def test_public_http_block_composes_with_evidence_failure(self):
        self.start_public_site()
        self.reply(PAYMENT_STATUS, {}, code=503)
        documents = bundle()
        checks = self.invoke(documents, 2, extra=self.public_options())
        self.assertEqual(checks["PUBLIC_PATH"], ("BLOCKED", "CHECKS_INCOMPLETE"))
        self.assertEqual(checks["PUBLIC_PATH_PAYMENT_CONFIGURATION"], ("BLOCKED", "TEMPORARILY_UNAVAILABLE"))
        documents["shipping"]["buyer"]["shipmentNoticeLinked"] = False
        checks = self.invoke(documents, 1, extra=self.public_options())
        self.assertEqual(checks["SHIPPING_NOTICE"], ("FAIL", "SHIPMENT_NOTICE_MISMATCH"))
        self.assertEqual(checks["PUBLIC_PATH"], ("BLOCKED", "CHECKS_INCOMPLETE"))


if __name__ == "__main__":
    unittest.main()
