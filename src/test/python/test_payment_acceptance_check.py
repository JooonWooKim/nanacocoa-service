import json
import subprocess
import tempfile
import unittest
from pathlib import Path


COMMAND = Path(__file__).resolve().parents[3] / "scripts" / "harness"
COMMIT = "12" * 20
OTHER_COMMIT = "34" * 20
TARGET = "private-production-fixture"
ORDER = "ev-0123456789abcdef"
AMOUNT = 85_000  # 82,000 items + 3,000 shipping in the synthetic first-sale fixture.
MARKER = "private-input-must-not-appear"


def manifest():
    identity = {"candidateCommit": COMMIT, "targetEnvironment": TARGET, "orderRef": ORDER}
    payment = {"approval": {"status": "CONFIRMED", "amountWon": AMOUNT},
               "refund": {"status": "FULL", "amountWon": AMOUNT}}
    return {
        "schemaVersion": 1, **identity, "approvedTotalWon": AMOUNT,
        "app": {**identity, **payment, "orderTotalWon": AMOUNT},
        "provider": {**identity, "approval": dict(payment["approval"]), "refund": dict(payment["refund"])},
        "buyer": {**identity, "orderPaymentCompleted": True, "orderRefundCompleted": True,
                  "paymentNoticeLinked": True, "refundNoticeLinked": True},
    }


class PaymentAcceptanceCheckTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory(prefix="nanacocoa-payment-acceptance-")
        self.addCleanup(temporary.cleanup)
        self.input = Path(temporary.name) / f"{MARKER} input.json"

    def invoke(self, *args, code):
        run = subprocess.run([COMMAND, "payment-acceptance-check", *args], cwd=self.input.parent,
                             capture_output=True, text=True, timeout=5)
        self.assertEqual(run.stderr, "")
        for value in (MARKER, str(self.input.parent), COMMIT, OTHER_COMMIT, TARGET, ORDER, str(AMOUNT)):
            self.assertNotIn(value, run.stdout)
        self.assertEqual(run.returncode, code, run.stdout)
        report = json.loads(run.stdout)
        self.assertEqual(report["exitCode"], code)
        self.assertEqual(report["result"], ("PASS", "FAIL", "BLOCKED")[code])
        self.assertEqual(set(report), {"schemaVersion", "result", "exitCode", "checks"})
        self.assertTrue(all(set(check) == {"id", "status", "reason"} for check in report["checks"]))
        return {check["id"]: (check["status"], check["reason"]) for check in report["checks"]}

    def check(self, document, code=0, candidate=COMMIT, target=TARGET):
        payload = document if isinstance(document, str) else json.dumps(document)
        self.input.write_text(payload, encoding="utf-8")
        return self.invoke("--input", self.input.name, "--candidate", candidate, "--target", target, code=code)

    def test_passes_one_approved_payment_refunded_in_full_including_shipping(self):
        checks = self.check(manifest())
        self.assertEqual(list(checks), ["IDENTITY", "APPROVAL", "REFUND", "BUYER"])
        self.assertTrue(all(status == "PASS" for status, _ in checks.values()))

    def test_candidate_and_environment_must_match_cli_and_every_source(self):
        self.assertEqual(self.check(manifest(), 1, candidate=OTHER_COMMIT)["IDENTITY"], ("FAIL", "CANDIDATE_MISMATCH"))
        self.assertEqual(self.check(manifest(), 1, target="other-production")["IDENTITY"], ("FAIL", "ENVIRONMENT_MISMATCH"))
        data = manifest()
        data["provider"]["candidateCommit"] = OTHER_COMMIT
        self.assertEqual(self.check(data, 1)["IDENTITY"], ("FAIL", "CANDIDATE_MISMATCH"))
        data = manifest()
        data["buyer"]["targetEnvironment"] = "other-production"
        self.assertEqual(self.check(data, 1)["IDENTITY"], ("FAIL", "ENVIRONMENT_MISMATCH"))

    def test_wrong_reference_cannot_match_by_amount_alone(self):
        data = manifest()
        data["provider"]["orderRef"] = "ev-abcdef0123456789"
        checks = self.check(data, 1)
        self.assertEqual(checks["IDENTITY"], ("FAIL", "ORDER_REFERENCE_MISMATCH"))
        self.assertEqual(checks["REFUND"], ("BLOCKED", "IDENTITY_UNVERIFIED"))

    def test_missing_identity_blocks_and_disables_comparison(self):
        data = manifest()
        del data["app"]["orderRef"]
        checks = self.check(data, 2)
        self.assertEqual(checks["IDENTITY"], ("BLOCKED", "IDENTITY_MISSING"))
        self.assertEqual(checks["APPROVAL"], ("BLOCKED", "IDENTITY_UNVERIFIED"))

    def test_matches_approved_total_app_order_and_each_transaction_amount(self):
        data = manifest()
        data["app"]["orderTotalWon"] = 82_000
        self.assertEqual(self.check(data, 1)["APPROVAL"], ("FAIL", "AMOUNT_MISMATCH"))
        for source in ("app", "provider"):
            for kind in ("approval", "refund"):
                with self.subTest(source=source, kind=kind):
                    data = manifest()
                    data[source][kind]["amountWon"] = 82_000
                    self.assertEqual(self.check(data, 1)[kind.upper()], ("FAIL", "AMOUNT_MISMATCH"))

    def test_partial_and_definite_failures_cannot_pass_as_full_refund(self):
        data = manifest()
        data["provider"]["refund"]["status"] = "PARTIAL"
        self.assertEqual(self.check(data, 1)["REFUND"], ("FAIL", "PARTIAL_REFUND"))
        data = manifest()
        data["app"]["approval"]["status"] = "FAILED"
        self.assertEqual(self.check(data, 1)["APPROVAL"], ("FAIL", "TRANSACTION_FAILED"))

    def test_pending_and_missing_transaction_evidence_remain_blocked(self):
        data = manifest()
        data["provider"]["refund"] = {"status": "PENDING", "amountWon": 0}
        self.assertEqual(self.check(data, 2)["REFUND"], ("BLOCKED", "TRANSACTION_PENDING"))
        data = manifest()
        del data["app"]["refund"]["amountWon"]
        self.assertEqual(self.check(data, 2)["REFUND"], ("BLOCKED", "TRANSACTION_EVIDENCE_MISSING"))
        data = manifest()
        del data["approvedTotalWon"]
        self.assertEqual(self.check(data, 2)["APPROVAL"], ("BLOCKED", "APPROVED_AMOUNT_MISSING"))

    def test_wrong_buyer_link_fails_and_missing_confirmation_blocks(self):
        data = manifest()
        data["buyer"]["refundNoticeLinked"] = False
        self.assertEqual(self.check(data, 1)["BUYER"], ("FAIL", "BUYER_CONFIRMATION_MISMATCH"))
        del data["buyer"]["refundNoticeLinked"]
        self.assertEqual(self.check(data, 2)["BUYER"], ("BLOCKED", "BUYER_CONFIRMATION_MISSING"))

    def test_only_allowlisted_fields_and_types_are_accepted(self):
        data = manifest()
        data["provider"]["paymentKey"] = MARKER
        self.assertEqual(self.check(data, 1)["INPUT"], ("FAIL", "INVALID_FIELDS"))
        for amount in (True, "85000", 1.5, -1, 2**53):
            with self.subTest(amount=amount):
                data = manifest()
                data["app"]["refund"]["amountWon"] = amount
                self.assertEqual(self.check(data, 1)["INPUT"], ("FAIL", "INVALID_FIELD_VALUE"))
        data = manifest()
        data["buyer"]["paymentNoticeLinked"] = 1
        self.assertEqual(self.check(data, 1)["INPUT"], ("FAIL", "INVALID_FIELD_VALUE"))

    def test_duplicate_keys_and_invalid_json_never_echo_input(self):
        duplicate = '{"app":{"orderRef":"' + MARKER + '","orderRef":null}}'
        self.assertEqual(self.check(duplicate, 1)["INPUT"], ("FAIL", "DUPLICATE_JSON_KEY"))
        self.assertEqual(self.check("{" + MARKER, 1)["INPUT"], ("FAIL", "INVALID_JSON"))

    def test_missing_cli_inputs_and_invalid_or_unavailable_files(self):
        self.assertEqual(self.invoke("--input", self.input.name, code=2)["INPUT"], ("BLOCKED", "ARGUMENTS_MISSING"))
        self.assertEqual(self.invoke("--input", self.input.name, "--input", "another.json", code=1)["INPUT"],
                         ("FAIL", "INVALID_ARGUMENTS"))
        args = ("--input", self.input.name, "--candidate", COMMIT, "--target", TARGET)
        self.assertEqual(self.invoke(*args, code=2)["INPUT"], ("BLOCKED", "INPUT_NOT_FOUND"))
        self.input.mkdir()
        self.assertEqual(self.invoke(*args, code=1)["INPUT"], ("FAIL", "NOT_REGULAR_FILE"))
        self.input.rmdir()
        self.assertEqual(self.check(" " * (64 * 1024 + 1), 1)["INPUT"], ("FAIL", "INPUT_TOO_LARGE"))


if __name__ == "__main__":
    unittest.main()
