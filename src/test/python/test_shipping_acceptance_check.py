import json
import subprocess
import tempfile
import unittest
from pathlib import Path


HARNESS = Path(__file__).resolve().parents[3] / "scripts" / "harness"
CANDIDATE = "12" * 20
OTHER_CANDIDATE = "34" * 20
TARGET = "private-shipping-fixture"
OTHER_TARGET = "other-shipping-fixture"
ORDER = "ev-0123456789abcdef"
OTHER_ORDER = "ev-abcdef0123456789"
PRIVATE_VALUE = "private-shipping-input-value"


def manifest(status="SHIPPED"):
    identity = {"candidateCommit": CANDIDATE, "targetEnvironment": TARGET, "orderRef": ORDER}
    return {
        "schemaVersion": 1,
        **identity,
        "operation": {**identity, "shipmentStatus": status},
        "buyer": {**identity, "shipmentStatus": status, "carrierMatches": True,
                  "trackingMatches": True, "shipmentNoticeLinked": True},
    }


class ShippingAcceptanceCheckTest(unittest.TestCase):
    def invoke(self, document, code, candidate=CANDIDATE, target=TARGET):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / f"{PRIVATE_VALUE}.json"
            if document is not None:
                path.write_text(document if isinstance(document, str) else json.dumps(document), encoding="utf-8")
            result = subprocess.run(
                [HARNESS, "shipping-acceptance-check", "--input", path,
                 "--candidate", candidate, "--target", target],
                capture_output=True, text=True, timeout=5,
            )
        self.assertEqual(result.stderr, "")
        for value in (str(path), PRIVATE_VALUE, CANDIDATE, OTHER_CANDIDATE, TARGET, OTHER_TARGET, ORDER, OTHER_ORDER):
            self.assertNotIn(value, result.stdout)
        self.assertEqual(result.returncode, code, result.stdout)
        report = json.loads(result.stdout)
        self.assertEqual(set(report), {"schemaVersion", "result", "exitCode", "checks"})
        self.assertEqual(report["schemaVersion"], 1)
        self.assertEqual(report["exitCode"], code)
        self.assertEqual(report["result"], ("PASS", "FAIL", "BLOCKED")[code])
        self.assertTrue(all(set(row) == {"id", "status", "reason"} for row in report["checks"]))
        return {row["id"]: (row["status"], row["reason"]) for row in report["checks"]}

    def test_confirmed_shipped_and_delivered(self):
        for status in ("SHIPPED", "DELIVERED"):
            with self.subTest(status=status):
                checks = self.invoke(manifest(status), 0)
                self.assertEqual(list(checks), ["IDENTITY", "SHIPMENT", "DELIVERY", "NOTICE"])
                self.assertTrue(all(status == "PASS" for status, _ in checks.values()))

    def test_candidate_target_and_order_reference_must_match(self):
        self.assertEqual(self.invoke(manifest(), 1, candidate=OTHER_CANDIDATE)["IDENTITY"],
                         ("FAIL", "CANDIDATE_MISMATCH"))
        self.assertEqual(self.invoke(manifest(), 1, target=OTHER_TARGET)["IDENTITY"],
                         ("FAIL", "ENVIRONMENT_MISMATCH"))
        for field, value, reason in (
            ("candidateCommit", OTHER_CANDIDATE, "CANDIDATE_MISMATCH"),
            ("targetEnvironment", OTHER_TARGET, "ENVIRONMENT_MISMATCH"),
            ("orderRef", OTHER_ORDER, "ORDER_REFERENCE_MISMATCH"),
        ):
            with self.subTest(field=field):
                data = manifest()
                data["buyer"][field] = value
                checks = self.invoke(data, 1)
                self.assertEqual(checks["IDENTITY"], ("FAIL", reason))
                self.assertEqual(checks["NOTICE"], ("BLOCKED", "IDENTITY_UNVERIFIED"))

    def test_missing_identity_disables_shipment_checks(self):
        data = manifest()
        del data["operation"]["orderRef"]
        checks = self.invoke(data, 2)
        self.assertEqual(checks["IDENTITY"], ("BLOCKED", "IDENTITY_MISSING"))
        self.assertEqual(checks["SHIPMENT"], ("BLOCKED", "IDENTITY_UNVERIFIED"))

    def test_pending_and_missing_status_are_blocked(self):
        data = manifest()
        data["operation"]["shipmentStatus"] = "PENDING"
        self.assertEqual(self.invoke(data, 2)["SHIPMENT"], ("BLOCKED", "SHIPMENT_PENDING"))
        del data["operation"]["shipmentStatus"]
        self.assertEqual(self.invoke(data, 2)["SHIPMENT"], ("BLOCKED", "SHIPMENT_STATUS_MISSING"))

    def test_confirmed_status_mismatch_fails(self):
        data = manifest()
        data["buyer"]["shipmentStatus"] = "DELIVERED"
        self.assertEqual(self.invoke(data, 1)["SHIPMENT"], ("FAIL", "SHIPMENT_STATUS_MISMATCH"))

    def test_explicit_shipment_failure_overrides_pending_or_missing(self):
        data = manifest()
        data["operation"]["shipmentStatus"] = "PENDING"
        data["buyer"]["shipmentStatus"] = "FAILED"
        del data["buyer"]["carrierMatches"]
        self.assertEqual(self.invoke(data, 1)["SHIPMENT"], ("FAIL", "SHIPMENT_FAILED"))

    def test_carrier_and_tracking_mismatch_fail_and_missing_values_block(self):
        for field in ("carrierMatches", "trackingMatches"):
            with self.subTest(field=field):
                data = manifest()
                data["buyer"][field] = False
                self.assertEqual(self.invoke(data, 1)["DELIVERY"], ("FAIL", "DELIVERY_INFO_MISMATCH"))
                del data["buyer"][field]
                self.assertEqual(self.invoke(data, 2)["DELIVERY"], ("BLOCKED", "DELIVERY_INFO_MISSING"))

    def test_wrong_notice_fails_even_when_delivery_is_incomplete(self):
        data = manifest()
        del data["buyer"]["trackingMatches"]
        data["buyer"]["shipmentNoticeLinked"] = False
        checks = self.invoke(data, 1)
        self.assertEqual(checks["NOTICE"], ("FAIL", "SHIPMENT_NOTICE_MISMATCH"))
        self.assertEqual(checks["DELIVERY"], ("BLOCKED", "DELIVERY_INFO_MISSING"))
        del data["buyer"]["shipmentNoticeLinked"]
        self.assertEqual(self.invoke(data, 2)["NOTICE"], ("BLOCKED", "SHIPMENT_NOTICE_MISSING"))

    def test_unknown_fields_states_and_non_boolean_values_are_rejected(self):
        for field, value, reason in (
            ("trackingNumber", PRIVATE_VALUE, "INVALID_FIELDS"),
            ("shipmentStatus", PRIVATE_VALUE, "INVALID_FIELD_VALUE"),
            ("shipmentStatus", [], "INVALID_FIELD_VALUE"),
            ("shipmentNoticeLinked", 1, "INVALID_FIELD_VALUE"),
            ("carrierMatches", None, "INVALID_FIELD_VALUE"),
        ):
            with self.subTest(field=field, value=value):
                data = manifest()
                data["buyer"][field] = value
                self.assertEqual(self.invoke(data, 1)["INPUT"], ("FAIL", reason))

    def test_invalid_duplicate_oversize_and_absent_inputs(self):
        self.assertEqual(self.invoke(
            '{"buyer":{"trackingMatches":true,"trackingMatches":"' + PRIVATE_VALUE + '"}}', 1
        )["INPUT"], ("FAIL", "DUPLICATE_JSON_KEY"))
        self.assertEqual(self.invoke("{" + PRIVATE_VALUE, 1)["INPUT"], ("FAIL", "INVALID_JSON"))
        self.assertEqual(self.invoke(" " * (64 * 1024 + 1), 1)["INPUT"], ("FAIL", "INPUT_TOO_LARGE"))
        self.assertEqual(self.invoke(None, 2)["INPUT"], ("BLOCKED", "INPUT_NOT_FOUND"))


if __name__ == "__main__":
    unittest.main()
