import json
import os
import socket
import subprocess
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


COMMAND = Path(__file__).resolve().parents[3] / "scripts" / "harness"
MARKER = "private-fixture-must-not-appear"
HEALTH = "/actuator/health"
CATEGORIES = "/api/products/categories"
PRODUCT_LIST = "/api/products/search?page=1"
PRODUCT = "/api/products/42"
POLICIES = "/api/policies"
ORDER_INTAKE = "/api/orders/intake-status"
PAYMENT_STATUS = "/api/payments/checkout-status"
PATHS = [HEALTH, CATEGORIES, PRODUCT_LIST, PRODUCT, POLICIES]


class PublicPathFixture:
    def start_public_site(self):
        self.product = {"id": 42, "name": MARKER, "price": 41_000, "availability": "ON_SALE"}
        self.policy = {
            "revision": 4, "signupReady": True,
            "documents": [{"documentCode": code, "version": "v1", "title": MARKER} for code in
                          ("TERMS", "PRIVACY", "SELLER_INFO", "SHIPPING_RETURN", "EMAIL_RECEIVE")],
        }
        self.responses = {}
        self.requests = []
        self.delay_paths = set()
        self.disconnect_paths = set()
        self.release_response = threading.Event()
        self.reply(HEALTH, {"status": "UP"}, content_type="application/vnd.spring-boot.actuator.v3+json")
        self.reply(CATEGORIES, {"data": [{"id": 1, "name": MARKER, "sortOrder": 0}]})
        self.reply(PRODUCT_LIST, {"data": {"items": [self.product], "totalItems": 1, "page": 1, "totalPages": 1}})
        self.reply(PRODUCT, {"data": self.product})
        self.reply(POLICIES, {"data": self.policy})
        self.reply(ORDER_INTAKE, {"data": {"acceptingNewOrders": True}})
        self.reply(PAYMENT_STATUS, {"data": {"paymentConfigured": True}})
        fixture = self

        class Handler(BaseHTTPRequestHandler):
            def do_GET(self):
                fixture.requests.append((self.command, self.path, self.headers.get("Authorization"), self.headers.get("Cookie")))
                if self.path in fixture.disconnect_paths:
                    self.close_connection = True
                    self.connection.shutdown(socket.SHUT_RDWR)
                    return
                code, headers, body = fixture.responses.get(self.path, (404, {}, b"missing"))
                self.send_response(code)
                for name, value in headers.items():
                    self.send_header(name, value)
                self.send_header("Content-Length", str(len(body)))
                self.send_header("Set-Cookie", "session=" + MARKER)
                self.end_headers()
                if self.path in fixture.delay_paths:
                    fixture.release_response.wait(10)
                try:
                    self.wfile.write(body)
                except (BrokenPipeError, ConnectionResetError):
                    pass

            def log_message(self, *_args):
                pass

        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        worker = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.01}, daemon=True)
        worker.start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(worker.join)
        self.addCleanup(self.server.shutdown)
        self.addCleanup(self.release_response.set)
        self.origin = f"http://127.0.0.1:{self.server.server_port}"

    def reply(self, path, body, code=200, content_type="application/json", **headers):
        payload = body if isinstance(body, bytes) else json.dumps(body).encode()
        self.responses[path] = code, {"Content-Type": content_type, **headers}, payload


class PublicPathCheckTest(PublicPathFixture, unittest.TestCase):
    def setUp(self):
        self.start_public_site()

    def invoke(self, *args, code):
        env = {**os.environ, "HTTP_PROXY": "http://127.0.0.1:1", "http_proxy": "http://127.0.0.1:1", "NO_PROXY": "", "no_proxy": ""}
        run = subprocess.run([COMMAND, "public-path-check", *args], capture_output=True, text=True, timeout=30, env=env)
        self.assertEqual(run.stderr, "")
        self.assertNotIn(MARKER, run.stdout)
        self.assertNotIn(self.origin, run.stdout)
        self.assertEqual(run.returncode, code, run.stdout)
        report = json.loads(run.stdout)
        self.assertEqual(report["exitCode"], code)
        self.assertEqual(report["result"], ("PASS", "FAIL", "BLOCKED")[code])
        return {check["id"]: check for check in report["checks"]}

    def run_check(self, code=0, **overrides):
        flags = {"base-url": self.origin, "product-id": "42", "expected-availability": "ON_SALE",
                 "expected-policy-revision": "4", "expected-signup-ready": "true"}
        flags.update(overrides)
        return self.invoke(*(part for key, value in flags.items() for part in ("--" + key, value)), code=code)

    def assert_reason(self, check, reason):
        self.assertEqual(check["reason"], reason)

    def test_checks_only_fixed_public_paths_without_credentials_or_proxies(self):
        checks = self.run_check()
        self.assertNotIn("ORDER_INTAKE", checks)
        self.assertNotIn("PAYMENT_CONFIGURATION", checks)
        self.assertEqual(self.requests, [("GET", path, None, None) for path in PATHS])
        self.assertTrue(all(check["status"] == "PASS" for check in checks.values()))
        self.assertEqual(checks["PRODUCT_DETAIL"]["observed"], {"availability": "ON_SALE"})
        self.assertEqual(checks["POLICY_CATALOG"]["observed"], {"revision": 4, "signupReady": True})

    def test_order_intake_matches_both_explicit_expectations(self):
        for state, expectation in ((True, "true"), (False, "false")):
            with self.subTest(expectation=expectation):
                self.requests.clear()
                self.reply(ORDER_INTAKE, {"data": {"acceptingNewOrders": state, "extra": MARKER}})
                checks = self.run_check(**{"expected-order-intake": expectation})
                self.assertEqual(checks["ORDER_INTAKE"], {"id": "ORDER_INTAKE", "status": "PASS", "reason": "MATCH"})
                self.assertEqual(self.requests, [("GET", path, None, None) for path in [*PATHS, ORDER_INTAKE]])

    def test_order_intake_mismatch_fails_even_when_signup_and_sale_are_open(self):
        self.reply(ORDER_INTAKE, {"data": {"acceptingNewOrders": False}})
        checks = self.run_check(code=1, **{"expected-order-intake": "true"})
        self.assert_reason(checks["ORDER_INTAKE"], "ORDER_INTAKE_STATE_MISMATCH")
        self.assertEqual(checks["POLICY_CATALOG"]["status"], "PASS")
        self.assertEqual(checks["PRODUCT_DETAIL"]["status"], "PASS")

    def test_order_intake_requires_a_boolean(self):
        for body in ({}, {"data": []}, {"data": {}}, {"data": {"acceptingNewOrders": "true"}},
                     {"data": {"acceptingNewOrders": 1}}, {"data": {"acceptingNewOrders": None}}):
            with self.subTest(body=body):
                self.reply(ORDER_INTAKE, body)
                checks = self.run_check(code=1, **{"expected-order-intake": "true"})
                self.assert_reason(checks["ORDER_INTAKE"], "INVALID_RESPONSE_SHAPE")

    def test_order_intake_unavailability_blocks_but_permanent_failure_takes_precedence(self):
        self.reply(ORDER_INTAKE, {}, code=503)
        checks = self.run_check(code=2, **{"expected-order-intake": "false"})
        self.assert_reason(checks["ORDER_INTAKE"], "TEMPORARILY_UNAVAILABLE")
        self.delay_paths.add(ORDER_INTAKE)
        self.reply(ORDER_INTAKE, {"data": {"acceptingNewOrders": False}})
        self.reply(PRODUCT, {}, code=404)
        checks = self.run_check(code=1, **{"expected-order-intake": "false"})
        self.assert_reason(checks["ORDER_INTAKE"], "REQUEST_TIMEOUT")
        self.assert_reason(checks["PRODUCT_DETAIL"], "NOT_FOUND")

    def test_order_intake_does_not_follow_redirects(self):
        self.reply(ORDER_INTAKE, {}, code=302, Location=f"{self.origin}/{MARKER}")
        checks = self.run_check(code=1, **{"expected-order-intake": "true"})
        self.assert_reason(checks["ORDER_INTAKE"], "REDIRECT_REJECTED")
        self.assertEqual([path for _, path, _, _ in self.requests], [*PATHS, ORDER_INTAKE])

    def test_payment_configuration_checks_both_values_and_combines_with_intake(self):
        for configured, expectation in ((True, "true"), (False, "false")):
            with self.subTest(expectation=expectation):
                self.requests.clear()
                self.reply(PAYMENT_STATUS, {"data": {"paymentConfigured": configured, "extra": MARKER}})
                checks = self.run_check(**{"expected-payment-configured": expectation, "expected-order-intake": "true"})
                self.assertEqual(checks["PAYMENT_CONFIGURATION"],
                                 {"id": "PAYMENT_CONFIGURATION", "status": "PASS", "reason": "MATCH"})
                self.assertEqual(checks["ORDER_INTAKE"]["status"], "PASS")
                self.assertEqual(self.requests, [("GET", path, None, None) for path in [*PATHS, ORDER_INTAKE, PAYMENT_STATUS]])

    def test_payment_configuration_reports_mismatch_invalid_shape_and_http_errors(self):
        options = {"expected-payment-configured": "true"}
        self.reply(PAYMENT_STATUS, {"data": {"paymentConfigured": False}})
        self.assert_reason(self.run_check(code=1, **options)["PAYMENT_CONFIGURATION"], "PAYMENT_CONFIGURATION_MISMATCH")
        for body in ({"data": {}}, {"data": {"paymentConfigured": "true"}}, {"data": {"paymentConfigured": 1}}):
            with self.subTest(body=body):
                self.reply(PAYMENT_STATUS, body)
                self.assert_reason(self.run_check(code=1, **options)["PAYMENT_CONFIGURATION"], "INVALID_RESPONSE_SHAPE")
        self.reply(PAYMENT_STATUS, {}, code=503)
        self.assert_reason(self.run_check(code=2, **options)["PAYMENT_CONFIGURATION"], "TEMPORARILY_UNAVAILABLE")
        self.disconnect_paths.add(PAYMENT_STATUS)
        self.assert_reason(self.run_check(code=2, **options)["PAYMENT_CONFIGURATION"], "TRANSPORT_UNAVAILABLE")
        self.disconnect_paths.clear()
        self.requests.clear()
        self.reply(PAYMENT_STATUS, {}, code=302, Location=f"{self.origin}/{MARKER}")
        self.assert_reason(self.run_check(code=1, **options)["PAYMENT_CONFIGURATION"], "REDIRECT_REJECTED")
        self.assertEqual([path for _, path, _, _ in self.requests], [*PATHS, PAYMENT_STATUS])

    def test_allows_intentionally_disabled_signup_and_non_sale_stock_states(self):
        self.reply(POLICIES, {"data": {"revision": 0, "signupReady": False, "documents": []}})
        for availability in ("SOLD_OUT", "STOPPED"):
            self.product["availability"] = availability
            self.reply(PRODUCT, {"data": self.product})
            self.reply(PRODUCT_LIST, {"data": {"items": [], "totalItems": 0, "page": 1, "totalPages": 0}})
            self.assert_reason(self.run_check(**{"expected-availability": availability,
                                                "expected-policy-revision": "0", "expected-signup-ready": "false"})["PRODUCT_DETAIL"], "MATCH")

    def test_empty_search_is_a_failure_when_sale_is_expected(self):
        self.reply(PRODUCT_LIST, {"data": {"items": [], "totalItems": 0, "page": 1, "totalPages": 0}})
        self.assert_reason(self.run_check(code=1)["PRODUCT_LIST"], "PRODUCT_LIST_EMPTY")

    def test_detects_list_detail_revision_and_signup_disagreements(self):
        self.product["availability"] = "STOPPED"
        self.reply(PRODUCT_LIST, {"data": {"items": [self.product], "totalItems": 1, "page": 1, "totalPages": 1}})
        self.reply(PRODUCT, {"data": self.product})
        self.policy["revision"] = 5
        self.policy["signupReady"] = False
        self.reply(POLICIES, {"data": self.policy})
        checks = self.run_check(code=1)
        self.assert_reason(checks["PRODUCT_LIST"], "AVAILABILITY_MISMATCH")
        self.assert_reason(checks["PRODUCT_DETAIL"], "AVAILABILITY_MISMATCH")
        self.assert_reason(checks["POLICY_CATALOG"], "POLICY_REVISION_MISMATCH")
        self.assert_reason(self.run_check(code=1, **{"expected-policy-revision": "5"})["POLICY_CATALOG"], "SIGNUP_STATE_MISMATCH")

    def test_reports_redirect_without_following_location(self):
        self.reply(PRODUCT, {}, code=302, Location=f"{self.origin}/{MARKER}")
        self.assert_reason(self.run_check(code=1)["PRODUCT_DETAIL"], "REDIRECT_REJECTED")
        self.assertEqual([path for _, path, _, _ in self.requests], PATHS)

    def test_distinguishes_not_found_bad_json_wrong_shape_and_access_denied(self):
        self.reply(HEALTH, b"{" + MARKER.encode())
        self.reply(CATEGORIES, {"data": {"items": []}})
        self.reply(PRODUCT_LIST, {}, code=403)
        self.reply(PRODUCT, {}, code=404)
        checks = self.run_check(code=1)
        self.assert_reason(checks["HEALTH"], "INVALID_JSON")
        self.assert_reason(checks["PRODUCT_CATEGORIES"], "INVALID_RESPONSE_SHAPE")
        self.assert_reason(checks["PRODUCT_LIST"], "ACCESS_DENIED")
        self.assert_reason(checks["PRODUCT_DETAIL"], "NOT_FOUND")

    def test_temporary_failure_blocks_and_does_not_mask_permanent_failure(self):
        self.reply(HEALTH, {"status": "DOWN"}, code=503)
        self.reply(PRODUCT_LIST, {}, code=429)
        checks = self.run_check(code=2)
        for check_id in ("HEALTH", "PRODUCT_LIST"):
            self.assert_reason(checks[check_id], "TEMPORARILY_UNAVAILABLE")
        self.reply(PRODUCT, {"data": {**self.product, "id": 43}})
        self.assert_reason(self.run_check(code=1)["PRODUCT_DETAIL"], "PRODUCT_ID_MISMATCH")

    def test_transport_unavailability_returns_blocked(self):
        self.disconnect_paths.add(PRODUCT)
        checks = self.run_check(code=2)
        self.assert_reason(checks["PRODUCT_DETAIL"], "TRANSPORT_UNAVAILABLE")
        self.assertEqual(checks["POLICY_CATALOG"]["status"], "PASS")

    def test_body_timeout_blocks_only_that_check(self):
        self.delay_paths.add(HEALTH)
        checks = self.run_check(code=2)
        self.assert_reason(checks["HEALTH"], "REQUEST_TIMEOUT")
        self.assertEqual(checks["PRODUCT_DETAIL"]["status"], "PASS")

    def test_rejects_non_json_and_oversized_bodies(self):
        self.reply(PRODUCT, f"<html>{MARKER}</html>".encode(), content_type="text/html")
        self.reply(PRODUCT_LIST, b" " * (2 * 1024 * 1024 + 1))
        checks = self.run_check(code=1)
        self.assert_reason(checks["PRODUCT_DETAIL"], "UNEXPECTED_CONTENT_TYPE")
        self.assert_reason(checks["PRODUCT_LIST"], "RESPONSE_TOO_LARGE")

    def test_rejects_duplicate_keys_and_bogus_readiness_shapes(self):
        self.reply(HEALTH, b'{"status":"DOWN","status":"UP"}')
        self.reply(POLICIES, {"data": {"revision": 0, "signupReady": True, "documents": []}})
        checks = self.run_check(code=1)
        self.assert_reason(checks["HEALTH"], "INVALID_JSON")
        self.assert_reason(checks["POLICY_CATALOG"], "INVALID_RESPONSE_SHAPE")

    def test_invalid_or_missing_input_makes_no_network_requests(self):
        cases = [
            ({"base-url": f"{self.origin}/{MARKER}"}, "INVALID_ORIGIN"),
            ({"base-url": f"http://{MARKER}@127.0.0.1:{self.server.server_port}"}, "INVALID_ORIGIN"),
            ({"base-url": "http://example.test"}, "HTTPS_REQUIRED"),
            ({"base-url": self.origin + "?"}, "INVALID_ORIGIN"),
            ({"product-id": "9223372036854775808"}, "INVALID_EXPECTATION"),
            ({"product-id": "42/extra"}, "INVALID_EXPECTATION"),
            ({"expected-signup-ready": "1"}, "INVALID_EXPECTATION"),
            ({"expected-order-intake": "1"}, "INVALID_EXPECTATION"),
            ({"expected-payment-configured": "1"}, "INVALID_EXPECTATION"),
        ]
        for options, reason in cases:
            with self.subTest(options=options):
                self.assert_reason(self.run_check(code=1, **options)["INPUT"], reason)
        self.assert_reason(self.invoke("--base-url", self.origin, code=2)["INPUT"], "EXPECTATIONS_MISSING")
        self.assert_reason(self.invoke("--base-url", self.origin, "--base-url", self.origin, code=1)["INPUT"], "INVALID_ARGUMENTS")
        self.assertEqual(self.requests, [])


if __name__ == "__main__":
    unittest.main()
