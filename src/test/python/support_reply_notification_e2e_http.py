"""Verify private support reply notifications on the synthetic loopback app."""
import time
import uuid

from commerce_e2e_http import Session


def run():
    owner, other, admin = Session("buyer"), Session("other"), Session("admin")
    inquiries = "/api/support/inquiries"
    alerts = "/api/notifications"
    answer = "합성 문의 답변입니다."
    inquiry = owner.call("POST", inquiries, {"title": "답변 알림 검증", "body": "합성 문의"},
                         headers={"Idempotency-Key": str(uuid.uuid4())}, expected=(201,))[1]["data"]
    inquiry_id = str(inquiry["id"])
    reply = f"/api/admin/support/inquiries/{inquiry_id}/reply"
    admin.call("POST", reply, {"body": answer})
    admin.call("POST", reply, {"body": answer}, expected=(409,))
    for _ in range(30):
        inbox = owner.call("GET", alerts)[1]["data"]
        found = [row for row in inbox["items"] if row.get("inquiryId") == inquiry_id]
        if found:
            break
        time.sleep(0.5)
    assert len(found) == 1
    notice = found[0]
    assert notice["type"] == "SUPPORT_ANSWERED"
    assert not {"title", "replyBody", "body", "orderId"} & notice.keys()
    detail = f"{inquiries}/{inquiry_id}"
    other.call("GET", detail, expected=(404,))
    assert owner.call("GET", detail)[1]["data"]["replyBody"] == answer
    read = f"{alerts}/{notice['id']}/read"
    other.call("PUT", read, expected=(404,))
    owner.call("PUT", read, expected=(403,), csrf=False)
    timestamp = owner.call("PUT", read)[1]["data"]["readAt"]
    assert timestamp and owner.call("PUT", read)[1]["data"]["readAt"] == timestamp
    print("PASS: private reply notification, duplicate prevention, owner detail, CSRF and read replay")


def run_follow_up():
    owner, other, admin = Session("buyer"), Session("other"), Session("admin")
    inquiries = "/api/support/inquiries"
    operations = "/api/admin/support/inquiries"
    inquiry = owner.call("POST", inquiries, {"title": "추가 답변 종단 검증", "body": "최초 질문"},
                         headers={"Idempotency-Key": str(uuid.uuid4())}, expected=(201,))[1]["data"]
    inquiry_id = str(inquiry["id"])
    detail = f"{inquiries}/{inquiry_id}"
    question = f"{detail}/follow-up"
    answer = f"{operations}/{inquiry_id}/follow-up/reply"
    question_headers = {"Idempotency-Key": str(uuid.uuid4())}
    reply_headers = {"Idempotency-Key": str(uuid.uuid4())}
    owner.call("POST", question, {"body": "추가 질문"}, headers=question_headers, expected=(409,))
    admin.call("POST", f"{operations}/{inquiry_id}/reply", {"body": "최초 답변"})
    other.call("POST", question, {"body": "타인 문의"}, headers=question_headers, expected=(404,))
    owner.call("POST", question, {"body": "추가 질문"}, headers=question_headers, csrf=False, expected=(403,))
    added = owner.call("POST", question, {"body": "추가 질문"}, headers=question_headers, expected=(201,))[1]["data"]
    assert added["status"] == "ANSWERED" and added["followUp"]["question"] == "추가 질문"
    owner.call("POST", question, {"body": "추가 질문"}, headers=question_headers)
    pending = admin.call("GET", operations + "?status=FOLLOW_UP_PENDING")[1]["data"]["items"]
    assert any(item["id"] == inquiry["id"] and item["followUpStatus"] == "PENDING" for item in pending)
    owner.call("POST", answer, {"body": "권한 없음"}, headers=reply_headers, expected=(403,))
    admin.call("POST", answer, {"body": "추가 답변"}, headers=reply_headers, expected=(201,))
    admin.call("POST", answer, {"body": "추가 답변"}, headers=reply_headers)
    confirm = owner.call("GET", detail)[1]["data"]
    assert confirm["replyBody"] == "최초 답변" and confirm["followUp"]["reply"] == "추가 답변"
    assert confirm == admin.call("GET", f"{operations}/{inquiry_id}")[1]["data"]
    assert all(item["id"] != inquiry["id"] for item in
               admin.call("GET", operations + "?status=FOLLOW_UP_PENDING")[1]["data"]["items"])
    alerts = "/api/notifications"
    found = []
    for _ in range(30):
        found = [row for row in owner.call("GET", alerts)[1]["data"]["items"] if row.get("inquiryId") == inquiry_id]
        if len(found) == 2:
            break
        time.sleep(0.5)
    assert sorted(row["type"] for row in found) == ["SUPPORT_ANSWERED", "SUPPORT_FOLLOW_UP"]
    assert all(not {"title", "body", "replyBody", "followUp", "orderId"} & row.keys() for row in found)
    assert all(row.get("inquiryId") != inquiry_id for row in other.call("GET", alerts)[1]["data"]["items"])
    print("PASS: owner follow-up, operations queue, private second alert and idempotent writes")


if __name__ == "__main__":
    run()
    run_follow_up()
