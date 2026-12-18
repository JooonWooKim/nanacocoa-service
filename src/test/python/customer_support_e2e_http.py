"""Support flows against the synthetic commerceE2e loopback server."""
import json
import struct
import urllib.error
import zlib
import urllib.request
import uuid

from commerce_e2e_http import BASE, Session


def png():
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"\x00\x01\x02\x03")) + chunk(b"IEND", b""))


def check_photo(owner, other, admin, api, operations):
    csrf = owner.call("GET", "/api/auth/csrf")[1]["data"]
    boundary = uuid.uuid4().hex
    headers = {"Content-Type": "multipart/form-data; boundary=" + boundary,
               "Idempotency-Key": str(uuid.uuid4()), csrf["headerName"]: csrf["token"]}

    def upload(photo, expected, mime="image/png"):
        text = json.dumps({"title": "사진 문의", "body": "합성 본문"})
        parts = (f'--{boundary}\r\nContent-Disposition: form-data; name="inquiry"; filename="blob"\r\n'
                 f'Content-Type: application/json\r\n\r\n{text}\r\n--{boundary}\r\n'
                 f'Content-Disposition: form-data; name="photo"; filename="photo"\r\n'
                 f'Content-Type: {mime}\r\n\r\n').encode() + photo + f'\r\n--{boundary}--\r\n'.encode()
        try:
            response = owner.http.open(urllib.request.Request(BASE + api, parts, headers), timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            assert response.status == expected, (response.status, expected)
            return json.load(response)

    image = png()
    upload(image, 400, "image/jpeg")
    upload(image.ljust(2097153, b"x"), 413)
    saved = upload(image, 201)["data"]
    assert saved["hasAttachment"] and upload(image, 200)["data"]["id"] == saved["id"]
    upload(image + b"x", 409)
    path = f'/{saved["id"]}/attachment'
    other.call("GET", api + path, expected=(404,))
    other.call("GET", operations + path, expected=(403,))
    for session, route in [(owner, api), (admin, operations)]:
        with session.http.open(BASE + route + path, timeout=10) as response:
            assert response.headers["Content-Type"] == "image/png"
            assert response.headers["Cache-Control"] == "no-store"
            assert response.read().startswith(image[:8])
    print("PASS SUPPORT-HTTP-04: multipart validation, replay, conflict and private image")


def run():
    with urllib.request.urlopen(BASE + "/api/support/faq", timeout=10) as response:
        faq = json.load(response)["data"]
    assert any(item.get("policyHref") == "policies.html?document=SHIPPING_RETURN" for item in faq)
    print("PASS SUPPORT-HTTP-01: anonymous FAQ and approved-policy route")

    owner, other, admin = Session("buyer"), Session("other"), Session("admin")
    order = owner.call("POST", "/api/orders", {
        "recipientName": "가상 회원", "phoneNumber": "010-0000-0000", "shippingAddress": "합성 주소",
        "items": [{"productId": 1, "quantity": 1}],
    }, headers={"Idempotency-Key": str(uuid.uuid4())}, expected=(201,))[1]["data"]
    api = "/api/support/inquiries"
    operations = "/api/admin/support/inquiries"
    data = {"title": "HTTP 문의", "body": "합성 문의 내용", "orderId": order["orderId"]}
    headers = {"Idempotency-Key": str(uuid.uuid4())}
    other.call("POST", api, data, headers=headers, expected=(404,))
    owner.call("POST", api, data, headers=headers, expected=(403,), csrf=False)
    saved = owner.call("POST", api, data, headers=headers, expected=(201,))[1]["data"]
    repeated = owner.call("POST", api, data, headers=headers)[1]["data"]
    assert repeated["id"] == saved["id"] and repeated["orderId"] == order["orderId"]
    owner.call("POST", api, dict(data, title="변경 문의"), headers=headers, expected=(409,))
    detail = f"{api}/{saved['id']}"
    other.call("GET", detail, expected=(404,))
    assert owner.call("GET", detail)[1]["data"]["status"] == "PENDING"
    print("PASS SUPPORT-HTTP-02: optional order ownership, replay and private detail")

    assert "hasAttachment" not in saved
    check_photo(owner, other, admin, api, operations)
    answer_url = f"{operations}/{saved['id']}/reply"
    owner.call("POST", answer_url, {"body": "권한 없는 답변"}, expected=(403,))
    admin.call("POST", answer_url, {"body": "합성 운영자 답변"})
    admin.call("POST", answer_url, {"body": "중복 답변"}, expected=(409,))
    result = owner.call("GET", detail)[1]["data"]
    assert result["status"] == "ANSWERED" and result["replyBody"] == "합성 운영자 답변"
    state = owner.call("GET", "/api/orders/" + order["orderId"])[1]["data"]
    assert state["status"] == "CREATED"
    print("PASS SUPPORT-HTTP-03: operator answer once, owner sees reply, order unchanged")


if __name__ == "__main__":
    run()
