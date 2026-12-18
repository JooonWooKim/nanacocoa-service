"""Evaluate first-sale evidence together without writing to the release target."""

import sys

from first_sale_acceptance import arguments, emit, inspect_input, load_check, preflight


payment = load_check("payment-acceptance-check")
shipping = load_check("shipping-acceptance-check")
public_paths = load_check("public-path-check")
PUBLIC_OPTIONS = {
    "--public-origin": public_paths.parse_target,
    "--public-product-id": lambda value: public_paths.parse_integer(value, 1),
    "--public-policy-revision": lambda value: public_paths.parse_integer(value, 1),
}
OPTIONS = {"--preflight", "--payment", "--shipping", "--candidate", "--target"} | PUBLIC_OPTIONS.keys()


def prefixed(prefix, checks):
    return [preflight.check_result(f"{prefix}_{row['id']}", row["status"], row["reason"]) for row in checks]


def check_preflight(document, candidate, target):
    code, reason, checks = preflight.evaluate_manifest(document, candidate, target)
    summary = preflight.check_result("PREFLIGHT", ("PASS", "FAIL", "BLOCKED")[code], reason)
    return [summary, *prefixed("PREFLIGHT", checks)]


def check_release_identity(documents, candidate, target):
    complete = True
    for field, expected, reason in (
        ("candidateCommit", candidate, "CANDIDATE_MISMATCH"),
        ("targetEnvironment", target, "ENVIRONMENT_MISMATCH"),
    ):
        values = [expected, *(document.get(field) for document in documents)]
        observed = {value for value in values if value is not None}
        if len(observed) > 1:
            return preflight.check_result("RELEASE_IDENTITY", "FAIL", reason)
        complete = complete and None not in values
    if not complete:
        return preflight.check_result("RELEASE_IDENTITY", "BLOCKED", "IDENTITY_MISSING")
    return preflight.check_result("RELEASE_IDENTITY", "PASS", "IDENTITY_MATCH")


def check_order(payment_document, shipping_document):
    references = (payment_document.get("orderRef"), shipping_document.get("orderRef"))
    if None in references:
        return preflight.check_result("ORDER_REFERENCE", "BLOCKED", "ORDER_REFERENCE_MISSING")
    if references[0] != references[1]:
        return preflight.check_result("ORDER_REFERENCE", "FAIL", "ORDER_REFERENCE_MISMATCH")
    return preflight.check_result("ORDER_REFERENCE", "PASS", "ORDER_REFERENCE_MATCH")


def check_public_paths(values):
    try:
        options = {option: parse(values[option]) for option, parse in PUBLIC_OPTIONS.items() if option in values}
    except public_paths.CheckIssue as issue:
        return [preflight.check_result("PUBLIC_PATH", issue.status, issue.reason)]
    if not options:
        return []
    if options.keys() != PUBLIC_OPTIONS.keys():
        return [preflight.check_result("PUBLIC_PATH", "BLOCKED", "EXPECTATIONS_MISSING")]

    expected = public_paths.Expectations(
        product_id=options["--public-product-id"], availability="ON_SALE",
        policy_revision=options["--public-policy-revision"], signup_ready=True,
        order_intake=True, payment_configured=True,
    )
    checks = public_paths.run_checks(options["--public-origin"], expected)
    status, code = public_paths.summarize(checks)
    summary = preflight.check_result("PUBLIC_PATH", status,
                                     ("CHECKS_SATISFIED", "CHECKS_FAILED", "CHECKS_INCOMPLETE")[code])
    return [summary, *prefixed("PUBLIC_PATH", checks)]


def main(args):
    try:
        values = arguments(args, OPTIONS)
    except preflight.InvalidEvidence as error:
        return emit([preflight.check_result("INPUT", "FAIL", str(error))], success="REVIEWABLE")

    candidate, target = values.get("--candidate"), values.get("--target")
    release_document, release_checks = inspect_input(
        "PREFLIGHT", values.get("--preflight"), lambda document: check_preflight(document, candidate, target))
    payment_document, payment_checks = inspect_input(
        "INPUT", values.get("--payment"), lambda document: payment.compare(document, candidate, target))
    shipping_document, shipping_checks = inspect_input(
        "INPUT", values.get("--shipping"), lambda document: shipping.compare(document, candidate, target))
    checks = [
        check_release_identity((release_document, payment_document, shipping_document), candidate, target),
        check_order(payment_document, shipping_document),
        *release_checks,
        *prefixed("PAYMENT", payment_checks),
        *prefixed("SHIPPING", shipping_checks),
        *check_public_paths(values),
    ]
    return emit(checks, success="REVIEWABLE")


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
