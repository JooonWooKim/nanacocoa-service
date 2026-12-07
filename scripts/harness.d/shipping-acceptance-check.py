"""Compare redacted first-sale shipping and buyer notification evidence."""

import sys

from first_sale_acceptance import IDENTITY, check_identity, preflight, run, validate_identity_fields


SOURCES = ("operation", "buyer")
MANIFEST_FIELDS = IDENTITY | {"schemaVersion", *SOURCES}
DELIVERY_FIELDS = ("carrierMatches", "trackingMatches")
NOTICE_FIELD = "shipmentNoticeLinked"
BUYER_FIELDS = {*DELIVERY_FIELDS, NOTICE_FIELD}
CONFIRMED_STATES = {"SHIPPED", "DELIVERED"}
SHIPMENT_STATES = CONFIRMED_STATES | {"PENDING", "FAILED"}


def validate_manifest(document):
    preflight.require_object(document, MANIFEST_FIELDS)
    preflight.validate_present(document, "schemaVersion", lambda value: type(value) is int and value == 1)
    validate_identity_fields(document)
    for name in SOURCES:
        if name not in document:
            continue
        source = document[name]
        fields = BUYER_FIELDS if name == "buyer" else set()
        preflight.require_object(source, IDENTITY | {"shipmentStatus"} | fields)
        validate_identity_fields(source)
        preflight.validate_present(source, "shipmentStatus",
                                   lambda value: isinstance(value, str) and value in SHIPMENT_STATES)
        for field in fields:
            preflight.validate_present(source, field, lambda value: type(value) is bool)


def check_shipment(operation, buyer):
    states = (operation.get("shipmentStatus"), buyer.get("shipmentStatus"))
    if "FAILED" in states:
        return "FAIL", "SHIPMENT_FAILED"
    if "PENDING" in states:
        return "BLOCKED", "SHIPMENT_PENDING"
    if None in states:
        return "BLOCKED", "SHIPMENT_STATUS_MISSING"
    if states[0] != states[1]:
        return "FAIL", "SHIPMENT_STATUS_MISMATCH"
    return "PASS", "SHIPMENT_STATUS_MATCH"


def check_delivery(buyer):
    if any(buyer.get(field) is False for field in DELIVERY_FIELDS):
        return "FAIL", "DELIVERY_INFO_MISMATCH"
    if any(field not in buyer for field in DELIVERY_FIELDS):
        return "BLOCKED", "DELIVERY_INFO_MISSING"
    return "PASS", "DELIVERY_INFO_MATCH"


def check_notice(buyer):
    linked = buyer.get(NOTICE_FIELD)
    if linked is False:
        return "FAIL", "SHIPMENT_NOTICE_MISMATCH"
    if linked is None:
        return "BLOCKED", "SHIPMENT_NOTICE_MISSING"
    return "PASS", "SHIPMENT_NOTICE_MATCH"


def compare(document, candidate, target):
    validate_manifest(document)
    identity = check_identity(document, candidate, target, SOURCES)
    checks = [preflight.check_result("IDENTITY", *identity)]
    if identity[0] == "PASS":
        buyer = document["buyer"]
        outcomes = (("SHIPMENT", check_shipment(document["operation"], buyer)),
                    ("DELIVERY", check_delivery(buyer)),
                    ("NOTICE", check_notice(buyer)))
    else:
        outcomes = [(name, ("BLOCKED", "IDENTITY_UNVERIFIED")) for name in ("SHIPMENT", "DELIVERY", "NOTICE")]
    checks.extend(preflight.check_result(name, *outcome) for name, outcome in outcomes)
    return checks


if __name__ == "__main__":
    sys.exit(run(sys.argv[1:], compare))
