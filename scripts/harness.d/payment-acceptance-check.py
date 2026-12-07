"""Compare redacted first-sale payment evidence without contacting its sources."""

import sys

from first_sale_acceptance import IDENTITY, check_identity, preflight, run, validate_identity_fields


SOURCES = ("app", "provider", "buyer")
MANIFEST_FIELDS = IDENTITY | {"schemaVersion", "approvedTotalWon", *SOURCES}
BUYER_FIELDS = {"orderPaymentCompleted", "orderRefundCompleted", "paymentNoticeLinked", "refundNoticeLinked"}
TRANSACTION_STATES = {
    "approval": {"CONFIRMED", "PENDING", "FAILED"},
    "refund": {"FULL", "PARTIAL", "PENDING", "FAILED"},
}
MAX_WON = 2**53 - 1


def is_won(value, minimum=0):
    return type(value) is int and minimum <= value <= MAX_WON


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
    identity = check_identity(document, candidate, target, SOURCES)
    checks = [preflight.check_result("IDENTITY", *identity)]
    if identity[0] == "PASS":
        transactions = (("APPROVAL", check_amount(document, "approval", "CONFIRMED")),
                        ("REFUND", check_amount(document, "refund", "FULL")),
                        ("BUYER", check_buyer(document["buyer"])))
    else:
        transactions = [(name, ("BLOCKED", "IDENTITY_UNVERIFIED")) for name in ("APPROVAL", "REFUND", "BUYER")]
    checks.extend(preflight.check_result(name, *outcome) for name, outcome in transactions)
    return checks


if __name__ == "__main__":
    sys.exit(run(sys.argv[1:], compare))
