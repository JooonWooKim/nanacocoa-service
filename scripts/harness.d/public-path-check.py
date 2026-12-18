"""Check the public storefront contract of one explicitly selected origin."""

import http.client
import ipaddress
import json
import re
import signal
import socket
import ssl
import sys
from dataclasses import dataclass
from typing import Optional
from urllib.parse import urlsplit


MAX_BODY = 2 * 1024 * 1024
TIMEOUT_SECONDS = 5
MAX_LONG = 2**63 - 1
AVAILABILITIES = {"ON_SALE", "SOLD_OUT", "STOPPED"}
POLICY_CODES = {"TERMS", "PRIVACY", "SELLER_INFO", "SHIPPING_RETURN", "EMAIL_RECEIVE"}
REQUIRED_ARGUMENTS = {"--base-url", "--product-id", "--expected-availability",
                      "--expected-policy-revision", "--expected-signup-ready"}
ORDER_INTAKE_ARGUMENT = "--expected-order-intake"
PAYMENT_CONFIGURATION_ARGUMENT = "--expected-payment-configured"
ARGUMENTS = REQUIRED_ARGUMENTS | {ORDER_INTAKE_ARGUMENT, PAYMENT_CONFIGURATION_ARGUMENT}
DNS_LABEL = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")


class CheckIssue(Exception):
    def __init__(self, reason, status="FAIL", observed=None):
        super().__init__(reason)
        self.reason = reason
        self.status = status
        self.observed = observed


@dataclass(frozen=True)
class Target:
    scheme: str
    host: str
    port: Optional[int]


@dataclass(frozen=True)
class Expectations:
    product_id: int
    availability: str
    policy_revision: int
    signup_ready: bool
    order_intake: Optional[bool]
    payment_configured: Optional[bool]


def parse_target(value):
    if len(value) > 300 or any(ord(ch) < 33 or ord(ch) > 126 or ch in "\\%?#" for ch in value):
        raise CheckIssue("INVALID_ORIGIN")
    try:
        url = urlsplit(value)
        host, port = url.hostname, url.port
    except ValueError:
        raise CheckIssue("INVALID_ORIGIN") from None
    if url.scheme not in {"https", "http"} or not host or url.path not in {"", "/"} or port == 0:
        raise CheckIssue("INVALID_ORIGIN")
    authority = f"[{host}]" if ":" in host else host
    if url.netloc.lower() != (authority if port is None else f"{authority}:{port}"):
        raise CheckIssue("INVALID_ORIGIN")
    try:
        address = ipaddress.ip_address(host)
    except ValueError:
        address = None
        dns_name = host[:-1] if host.endswith(".") else host
        if len(dns_name) > 253 or not all(DNS_LABEL.fullmatch(label) for label in dns_name.split(".")):
            raise CheckIssue("INVALID_ORIGIN") from None
    if url.scheme == "http" and (address is None or not address.is_loopback):
        raise CheckIssue("HTTPS_REQUIRED")
    return Target(url.scheme, host, port)


def parse_integer(value, minimum):
    if not re.fullmatch(r"[0-9]{1,19}", value) or not minimum <= int(value) <= MAX_LONG:
        raise CheckIssue("INVALID_EXPECTATION")
    return int(value)


def parse_arguments(args):
    if len(args) % 2:
        raise CheckIssue("INVALID_ARGUMENTS")
    values = {}
    for flag, value in zip(args[::2], args[1::2]):
        if flag not in ARGUMENTS or flag in values or not value or value.startswith("--"):
            raise CheckIssue("INVALID_ARGUMENTS")
        values[flag] = value
    if not REQUIRED_ARGUMENTS <= values.keys():
        raise CheckIssue("EXPECTATIONS_MISSING", "BLOCKED")
    target = parse_target(values["--base-url"])
    availability = values["--expected-availability"]
    signup_ready = values["--expected-signup-ready"]
    order_intake = values.get(ORDER_INTAKE_ARGUMENT)
    payment_configured = values.get(PAYMENT_CONFIGURATION_ARGUMENT)
    if (availability not in AVAILABILITIES or signup_ready not in {"true", "false"}
            or order_intake not in {None, "true", "false"}
            or payment_configured not in {None, "true", "false"}):
        raise CheckIssue("INVALID_EXPECTATION")
    expected = Expectations(parse_integer(values["--product-id"], 1), availability,
                            parse_integer(values["--expected-policy-revision"], 0), signup_ready == "true",
                            None if order_intake is None else order_intake == "true",
                            None if payment_configured is None else payment_configured == "true")
    return target, expected


def check_http_status(status):
    if status == 200:
        return
    if 300 <= status < 400:
        raise CheckIssue("REDIRECT_REJECTED")
    if status == 404:
        raise CheckIssue("NOT_FOUND")
    if status in {401, 403}:
        raise CheckIssue("ACCESS_DENIED")
    if status in {408, 429} or 500 <= status < 600:
        raise CheckIssue("TEMPORARILY_UNAVAILABLE", "BLOCKED")
    raise CheckIssue("UNEXPECTED_HTTP_STATUS")


def unique_object(pairs):
    obj = dict(pairs)
    if len(obj) != len(pairs):
        raise ValueError("duplicate key")
    return obj


def reject_constant(_value):
    raise ValueError("invalid JSON constant")


def deadline(_signum, _frame):
    raise socket.timeout("request deadline exceeded")


def read_response(connection, path):
    signal.alarm(TIMEOUT_SECONDS)
    try:
        connection.request("GET", path, headers={"Accept": "application/json", "Cache-Control": "no-cache"})
        with connection.getresponse() as response:
            check_http_status(response.status)
            content_type = response.headers.get_content_type()
            if content_type != "application/json" and not (content_type.startswith("application/") and content_type.endswith("+json")):
                raise CheckIssue("UNEXPECTED_CONTENT_TYPE")
            payload = response.read(MAX_BODY + 1)
            if len(payload) > MAX_BODY:
                raise CheckIssue("RESPONSE_TOO_LARGE")
            return json.loads(payload.decode("utf-8"), object_pairs_hook=unique_object, parse_constant=reject_constant)
    finally:
        signal.alarm(0)
        connection.close()


def get_json(target, path):
    connection_type = http.client.HTTPSConnection if target.scheme == "https" else http.client.HTTPConnection
    # A slightly later socket timeout backs up the per-request deadline without racing it.
    connection = connection_type(target.host, target.port, timeout=TIMEOUT_SECONDS + 1)
    try:
        return read_response(connection, path)
    except ssl.SSLCertVerificationError:
        raise CheckIssue("TLS_CERTIFICATE_INVALID") from None
    except (TimeoutError, socket.timeout):
        raise CheckIssue("REQUEST_TIMEOUT", "BLOCKED") from None
    except (OSError, http.client.HTTPException):
        raise CheckIssue("TRANSPORT_UNAVAILABLE", "BLOCKED") from None
    except (ValueError, RecursionError):
        raise CheckIssue("INVALID_JSON") from None


def require_shape(valid):
    if not valid:
        raise CheckIssue("INVALID_RESPONSE_SHAPE")


def unsigned(value, minimum=0):
    return type(value) is int and minimum <= value <= MAX_LONG


def nonblank(value):
    return isinstance(value, str) and bool(value.strip())


def valid_product(item):
    return (isinstance(item, dict) and unsigned(item.get("id"), 1) and nonblank(item.get("name"))
            and unsigned(item.get("price")) and isinstance(item.get("availability"), str)
            and item["availability"] in AVAILABILITIES)


def check_health(body):
    require_shape(isinstance(body, dict) and nonblank(body.get("status")))
    if body["status"] != "UP":
        raise CheckIssue("SERVICE_NOT_UP", "BLOCKED")


def check_categories(body):
    data = body.get("data") if isinstance(body, dict) else None
    require_shape(isinstance(data, list) and all(isinstance(item, dict) and unsigned(item.get("id"), 1)
                                                  and nonblank(item.get("name")) for item in data))


def match_availability(product, expected):
    observed = {"availability": product["availability"]}
    if product["availability"] != expected.availability:
        raise CheckIssue("AVAILABILITY_MISMATCH", observed=observed)
    return observed


def check_product_list(body, expected):
    data = body.get("data") if isinstance(body, dict) else None
    require_shape(isinstance(data, dict) and unsigned(data.get("page"), 1) and data["page"] == 1
                  and unsigned(data.get("totalItems")) and unsigned(data.get("totalPages"))
                  and isinstance(data.get("items"), list) and all(valid_product(item) for item in data["items"])
                  and len(data["items"]) <= data["totalItems"])
    if not data["items"] and (data["totalItems"] > 0 or expected.availability == "ON_SALE"):
        raise CheckIssue("PRODUCT_LIST_EMPTY")
    selected = next((item for item in data["items"] if item["id"] == expected.product_id), None)
    return match_availability(selected, expected) if selected is not None else None


def check_product_detail(body, expected):
    data = body.get("data") if isinstance(body, dict) else None
    require_shape(valid_product(data))
    if data["id"] != expected.product_id:
        raise CheckIssue("PRODUCT_ID_MISMATCH")
    return match_availability(data, expected)


def check_policy(body, expected):
    data = body.get("data") if isinstance(body, dict) else None
    require_shape(isinstance(data, dict) and unsigned(data.get("revision"))
                  and type(data.get("signupReady")) is bool and isinstance(data.get("documents"), list))
    observed = {"revision": data["revision"], "signupReady": data["signupReady"]}
    documents = data["documents"]
    if data["revision"] == 0:
        require_shape(not documents and not data["signupReady"])
    else:
        require_shape(len(documents) == len(POLICY_CODES) and all(isinstance(doc, dict)
                      and nonblank(doc.get("documentCode")) and nonblank(doc.get("version")) for doc in documents)
                      and {doc["documentCode"] for doc in documents} == POLICY_CODES)
    if data["revision"] != expected.policy_revision:
        raise CheckIssue("POLICY_REVISION_MISMATCH", observed=observed)
    if data["signupReady"] != expected.signup_ready:
        raise CheckIssue("SIGNUP_STATE_MISMATCH", observed=observed)
    return observed


def check_boolean_status(body, field, expected, mismatch_reason):
    data = body.get("data") if isinstance(body, dict) else None
    require_shape(isinstance(data, dict) and type(data.get(field)) is bool)
    if data[field] != expected:
        raise CheckIssue(mismatch_reason)


def result(check_id, status, reason, observed=None):
    check = {"id": check_id, "status": status, "reason": reason}
    if observed is not None:
        check["observed"] = observed
    return check


def run_checks(target, expected):
    signal.signal(signal.SIGALRM, deadline)
    probes = [
        ("HEALTH", "/actuator/health", check_health),
        ("PRODUCT_CATEGORIES", "/api/products/categories", check_categories),
        ("PRODUCT_LIST", "/api/products/search?page=1", lambda body: check_product_list(body, expected)),
        ("PRODUCT_DETAIL", f"/api/products/{expected.product_id}", lambda body: check_product_detail(body, expected)),
        ("POLICY_CATALOG", "/api/policies", lambda body: check_policy(body, expected)),
    ]
    if expected.order_intake is not None:
        probes.append(("ORDER_INTAKE", "/api/orders/intake-status",
                       lambda body: check_boolean_status(body, "acceptingNewOrders", expected.order_intake,
                                                         "ORDER_INTAKE_STATE_MISMATCH")))
    if expected.payment_configured is not None:
        probes.append(("PAYMENT_CONFIGURATION", "/api/payments/checkout-status",
                       lambda body: check_boolean_status(body, "paymentConfigured", expected.payment_configured,
                                                         "PAYMENT_CONFIGURATION_MISMATCH")))
    checks = []
    for check_id, path, validate in probes:
        try:
            observed = validate(get_json(target, path))
            checks.append(result(check_id, "PASS", "MATCH", observed))
        except CheckIssue as issue:
            checks.append(result(check_id, issue.status, issue.reason, issue.observed))
    return checks


def summarize(checks):
    statuses = {check["status"] for check in checks}
    return next((item for item in (("FAIL", 1), ("BLOCKED", 2)) if item[0] in statuses), ("PASS", 0))


def main(args):
    try:
        target, expected = parse_arguments(args)
    except CheckIssue as issue:
        checks = [result("INPUT", issue.status, issue.reason)]
    else:
        checks = run_checks(target, expected)
    status, code = summarize(checks)
    print(json.dumps({"schemaVersion": 1, "result": status, "exitCode": code, "checks": checks}, separators=(",", ":")))
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
