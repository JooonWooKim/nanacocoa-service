"""Compare redacted first-sale payment evidence without contacting its sources."""

import importlib.util
import json
import sys
from pathlib import Path


spec = importlib.util.spec_from_file_location("release_preflight", Path(__file__).with_name("release-preflight.py"))
preflight = importlib.util.module_from_spec(spec)
spec.loader.exec_module(preflight)

ARGS = {"--input", "--candidate", "--target"}
IDENTITY = {"candidateCommit", "targetEnvironment", "orderRef"}
SOURCES = ("app", "provider", "buyer")
MANIFEST_FIELDS = IDENTITY | {"schemaVersion", "approvedTotalWon", *SOURCES}
BUYER_FIELDS = {"orderPaymentCompleted", "orderRefundCompleted", "paymentNoticeLinked", "refundNoticeLinked"}
TRANSACTION_STATES = {
    "approval": {"CONFIRMED", "PENDING", "FAILED"},
    "refund": {"FULL", "PARTIAL", "PENDING", "FAILED"},
}
MAX_WON = 2**53 - 1


def is_candidate(value):
    return preflight.matches(preflight.SHA, value)


def is_target(value):
    return preflight.is_label(value) and value not in preflight.TECHNICAL_ENVIRONMENTS.values()


def is_won(value, minimum=0):
    return type(value) is int and minimum <= value <= MAX_WON


def arguments(args):
    if len(args) % 2:
        raise preflight.InvalidEvidence("INVALID_ARGUMENTS")
    values = {}
    for option, value in zip(args[::2], args[1::2]):
        if option not in ARGS or option in values or not value or value.startswith("--"):
            raise preflight.InvalidEvidence("INVALID_ARGUMENTS")
        values[option] = value
    preflight.validate_present(values, "--candidate", is_candidate)
    preflight.validate_present(values, "--target", is_target)
    return values


def validate_identity_fields(document):
    preflight.validate_present(document, "candidateCommit", is_candidate)
    preflight.validate_present(document, "targetEnvironment", is_target)
    preflight.validate_present(document, "orderRef", lambda value: preflight.matches(preflight.EVIDENCE_ID, value))


def validate_transaction(row, kind):
    preflight.require_object(row, {"status", "amountWon"})
    preflight.validate_present(row, "status", lambda value: isinstance(value, str) and value in TRANSACTION_STATES[kind])
    preflight.validate_present(row, "amountWon", is_won)


def validate_manifest(document):
    preflight.require_object(document, MANIFEST_FIELDS)
    preflight.validate_present(document, "schemaVersion", lambda value: type(value) is int and value == 1)
    preflight.validate_present(document, "approvedTotalWon", lambda value: is_won(value, 1))
    validate_identity_fields(document)
    for name, extra_fields in (("app", {"orderTotalWon", *TRANSACTION_STATES}),
                               ("provider", set(TRANSACTION_STATES)), ("buyer", BUYER_FIELDS)):
        if name not in document:
            continue
        source = document[name]
        preflight.require_object(source, IDENTITY | extra_fields)
        validate_identity_fields(source)
        if name == "buyer":
            for field in BUYER_FIELDS:
                preflight.validate_present(source, field, lambda value: type(value) is bool)
        else:
            preflight.validate_present(source, "orderTotalWon", is_won)
            for kind in TRANSACTION_STATES.keys() & source.keys():
                validate_transaction(source[kind], kind)


def check_identity(document, candidate, target):
    sources = [document] + [document.get(name, {}) for name in SOURCES]
    for field, expected, reason in (("candidateCommit", candidate, "CANDIDATE_MISMATCH"),
                                    ("targetEnvironment", target, "ENVIRONMENT_MISMATCH"),
                                    ("orderRef", document.get("orderRef"), "ORDER_REFERENCE_MISMATCH")):
        observed = {source[field] for source in sources if field in source}
        if len(observed) > 1 or (expected is not None and observed - {expected}):
            return "FAIL", reason
    if "schemaVersion" not in document or any(not IDENTITY <= source.keys() for source in sources):
        return "BLOCKED", "IDENTITY_MISSING"
    return "PASS", "IDENTITY_MATCH"


def check_amount(document, kind, final_status):
    app, provider = document["app"], document["provider"]
    observations = (app.get(kind, {}), provider.get(kind, {}))
    states = {record.get("status") for record in observations}
    if "FAILED" in states:
        return "FAIL", "TRANSACTION_FAILED"
    if "PARTIAL" in states:
        return "FAIL", "PARTIAL_REFUND"

    approved = document.get("approvedTotalWon")
    if approved is None:
        return "BLOCKED", "APPROVED_AMOUNT_MISSING"
    amounts = [record["amountWon"] for record in observations
               if record.get("status") == final_status and "amountWon" in record]
    if kind == "approval" and "orderTotalWon" in app:
        amounts.append(app["orderTotalWon"])
    if any(amount != approved for amount in amounts):
        return "FAIL", "AMOUNT_MISMATCH"
    if "PENDING" in states:
        return "BLOCKED", "TRANSACTION_PENDING"
    if len(amounts) != (3 if kind == "approval" else 2):
        return "BLOCKED", "TRANSACTION_EVIDENCE_MISSING"
    return "PASS", "AMOUNTS_MATCH"


def check_buyer(buyer):
    if any(buyer.get(field) is False for field in BUYER_FIELDS):
        return "FAIL", "BUYER_CONFIRMATION_MISMATCH"
    if not BUYER_FIELDS <= buyer.keys():
        return "BLOCKED", "BUYER_CONFIRMATION_MISSING"
    return "PASS", "BUYER_CONFIRMATION_MATCH"


def compare(document, candidate, target):
    validate_manifest(document)
    identity = check_identity(document, candidate, target)
    checks = [preflight.check_result("IDENTITY", *identity)]
    if identity[0] == "PASS":
        transactions = (("APPROVAL", check_amount(document, "approval", "CONFIRMED")),
                        ("REFUND", check_amount(document, "refund", "FULL")),
                        ("BUYER", check_buyer(document["buyer"])))
    else:
        transactions = [(name, ("BLOCKED", "IDENTITY_UNVERIFIED")) for name in ("APPROVAL", "REFUND", "BUYER")]
    checks.extend(preflight.check_result(name, *outcome) for name, outcome in transactions)
    return checks


def emit(checks):
    statuses = {check["status"] for check in checks}
    status, code = next((item for item in (("FAIL", 1), ("BLOCKED", 2)) if item[0] in statuses), ("PASS", 0))
    print(json.dumps({"schemaVersion": 1, "result": status, "exitCode": code, "checks": checks}, separators=(",", ":")))
    return code


def main(args):
    try:
        values = arguments(args)
        if ARGS != values.keys():
            return emit([preflight.check_result("INPUT", "BLOCKED", "ARGUMENTS_MISSING")])
        document = preflight.read_manifest(values["--input"])
        return emit(compare(document, values["--candidate"], values["--target"]))
    except preflight.InvalidEvidence as error:
        status, reason = "FAIL", str(error)
    except FileNotFoundError:
        status, reason = "BLOCKED", "INPUT_NOT_FOUND"
    except IsADirectoryError:
        status, reason = "FAIL", "NOT_REGULAR_FILE"
    except OSError:
        status, reason = "FAIL", "INPUT_UNREADABLE"
    except (ValueError, RecursionError):
        status, reason = "FAIL", "INVALID_JSON"
    return emit([preflight.check_result("INPUT", status, reason)])


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
