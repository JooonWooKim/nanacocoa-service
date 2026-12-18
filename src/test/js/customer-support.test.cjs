const {test} = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const source = fs.readFileSync("src/main/resources/static/customer-support.js", "utf8");
const tick = () => new Promise(resolve => setImmediate(resolve));

class Element {
  events = {};
  children = [];
  elements = {};
  files = [];
  set value(value) {
    this.current = value;
    if (!value) this.files = [];
  }
  get value() { return this.current || ""; }
  setAttribute(name, value) { this[name] = value; }
  removeAttribute(name) { delete this[name]; }
  focus() { this.focused = true; }
  hidden = false;
  addEventListener(type, handler) { this.events[type] = handler; }
  replaceChildren(...children) { this.children = children; }
  append(...children) { this.children.push(...children); }
  reset() { for (const item of Object.values(this.elements)) item.value = ""; }
}
function harness(handler, search = "", session = () => ({authenticated: true, checkoutAccount: "fixture"}), admin = false) {
  const nodes = new Map();
  function node(key) {
    if (!nodes.has(key)) nodes.set(key, new Element());
    return nodes.get(key);
  }
  const form = node("[data-support-create]");
  form.elements = {title: new Element(), body: new Element(), orderId: new Element(), photo: new Element()};
  form.querySelector = node;
  const forms = ["create", "follow-up", "reply", "follow-up-reply"];
  for (const name of forms.slice(1)) {
    const form = node(`[data-support-${name}]`);
    form.elements = {body: new Element()};
    form.querySelector = key => node(`${name} ${key}`);
    form.hidden = true;
  }
  const absent = admin ? ["create", "follow-up"] : ["reply", "follow-up-reply", "filter"];
  const root = {dataset: {supportInquiries: admin ? "admin" : ""},
    querySelector: selector => absent.some(name => selector === `[data-support-${name}]`) ? null : node(selector)};
  const events = {};
  const calls = [];
  const revoked = [];
  let keys = 0;
  vm.runInNewContext(source, {
    FormData, Blob, URL: {createObjectURL: () => "blob:fixture", revokeObjectURL: url => revoked.push(url)},
    fetch: async (url, options) => {
      calls.push({url, options});
      return handler(url, options);
    },
    AbortController, URLSearchParams, Option: class { constructor(text, value) { this.text = text; this.value = value; } },
    document: {querySelector: selector => selector === "[data-support-inquiries]" ? root : null,
      createElement: () => new Element()},
    window: {location: {search}, addEventListener: (type, fn) => { events[type] = fn; }},
    supportInquiryId: value => /^[1-9][0-9]{0,18}$/.test(value || "") ? value : null,
    randomUuid: () => "key-" + ++keys,
    requestAuth: async (url, options) => {
      calls.push({url, options});
      if (url === "/api/auth/session") return {ok: true, ...session()};
      if (url.includes("?page")) return {ok: true, data: {items: admin ? [{id: 42, status: "ANSWERED", followUpStatus: "PENDING"}] : [],
        page: 0, hasNext: false}};
      return handler(url, options);
    },
    readJson: async response => response,
  });
  return {form, events, calls, node, revoked, submit: () => form.events.submit({preventDefault() {}})};
}

test("응답 유실 뒤 같은 입력은 기존 키를 재사용하고 수정한 입력에는 새 키를 쓴다", async () => {
  const h = harness(() => Promise.reject(new Error("응답 유실")));
  await tick();
  h.form.elements.title.value = "제목";
  h.form.elements.body.value = "본문";
  h.submit();
  await tick();
  assert.equal(h.form.elements.body.value, "본문");
  h.submit();
  await tick();
  h.form.elements.body.value = "수정한 본문";
  h.submit();
  await tick();
  const writes = h.calls.filter(call => call.options.method === "POST");
  assert.deepEqual(writes.map(call => call.options.headers["Idempotency-Key"]), ["key-1", "key-1", "key-2"]);
  assert.equal(writes[0].options.headers["X-Checkout-Account"], "fixture");
});

test("뒤로 가기 복원은 진행 중 쓰기를 반복하지 않고 늦은 응답도 버린다", async () => {
  let resolve;
  const h = harness(() => new Promise(r => { resolve = r; }));
  await tick();
  h.form.elements.title.value = "합성 제목";
  h.form.elements.body.value = "합성 본문";
  h.submit();
  await tick();
  h.events.pagehide();
  h.events.pageshow({persisted: true});
  resolve({ok: true, data: {id: 1, title: "오래된 제목", body: "오래된 내용", status: "PENDING"}});
  await tick();
  assert.equal(h.form.elements.body.value, "");
  assert.equal(h.calls.filter(call => call.options.method === "POST").length, 1);
  assert.equal(h.calls.filter(call => call.url.includes("?page")).length, 2);
  assert.equal(h.node("[data-support-detail]").children.length, 0);
});

test("알림 링크는 로그인 복귀 경로를 보존하고 문의를 조회만 한다", async () => {
  const data = {id: 42, title: "합성 제목", body: "합성 본문", status: "ANSWERED", replyBody: "합성 답변"};
  const h = harness(() => ({ok: true, data}), "?inquiryId=42");
  await tick();
  assert.equal(h.node("[data-support-login]").href, "login.html?return=support-inquiries&inquiryId=42");
  assert.equal(h.calls.filter(({url}) => url === "/api/support/inquiries/42").length, 1);
  assert.equal(h.node("[data-support-detail]").children[4].textContent, "합성 답변");
  assert.ok(h.calls.every(({options}) => !options.method));
});

test("계정을 바꾸면 알림으로 연 문의의 늦은 답변을 폐기한다", async () => {
  let checkoutAccount = "fixture", finish;
  const h = harness(() => new Promise(resolve => { finish = resolve; }), "?inquiryId=42",
    () => ({authenticated: true, checkoutAccount}));
  await tick();
  assert.equal(typeof finish, "function");
  checkoutAccount = "other";
  await h.events.focus();
  finish({ok: true, data: {id: 42, title: "이전 문의", status: "ANSWERED"}});
  await tick();
  assert.equal(h.node("[data-support-detail]").children.length, 0);
  assert.equal(h.node("[data-support-private]").hidden, true);
  assert.equal(h.node("[data-support-login]").hidden, false);
});

test("추가 질문은 응답 유실 시 입력과 요청 키를 유지하고 성공하면 대화에 표시한다", async () => {
  const detail = {id: 42, title: "합성 문의", body: "본문", status: "ANSWERED", replyBody: "최초 답변"};
  let attempts = 0;
  const h = harness((url, options) => {
    if (options.method !== "POST") return {ok: true, data: detail};
    if (++attempts === 1) throw new Error("응답 유실");
    return {ok: true, data: {...detail, followUp: {question: "<b>추가 질문</b>", askedAt: "2026-12-05T00:00:00"}}};
  }, "?inquiryId=42");
  await tick();
  const form = h.node("[data-support-follow-up]");
  assert.equal(form.hidden, false);
  form.elements.body.value = "<b>추가 질문</b>";
  form.events.submit({preventDefault() {}});
  await tick();
  assert.equal(form.elements.body.value, "<b>추가 질문</b>");
  form.events.submit({preventDefault() {}});
  await tick();
  assert.equal(form.hidden, true);
  const writes = h.calls.filter(({options}) => options.method === "POST");
  assert.deepEqual(writes.map(({url}) => url), Array(2).fill("/api/support/inquiries/42/follow-up"));
  assert.deepEqual(writes.map(({options}) => options.headers["Idempotency-Key"]), ["key-1", "key-1"]);
  assert.ok(h.node("[data-support-detail]").children.some(node => node.textContent === "<b>추가 질문</b>"));
});

test("운영자는 추가 답변 대기 목록에서 최초 답변과 별도로 추가 답변을 확정한다", async () => {
  const detail = {id: 42, title: "합성 문의", body: "본문", status: "ANSWERED", replyBody: "최초 답변",
    followUp: {question: "추가 질문", askedAt: "2026-12-05T00:00:00"}};
  const h = harness((url, options) => ({ok: true, data: options.method === "POST"
    ? {...detail, followUp: {...detail.followUp, reply: "추가 답변", repliedAt: "2026-12-05T01:00:00"}}
    : detail}), "", () => ({authenticated: true, checkoutAccount: "operator", admin: true}), true);
  await tick();
  const filter = h.node("[data-support-filter]");
  filter.value = "FOLLOW_UP_PENDING";
  await filter.events.change();
  assert.match(h.calls.filter(({url}) => url.includes("?page")).at(-1).url, /status=FOLLOW_UP_PENDING$/);
  await h.node("[data-support-list]").children[0].children[0].events.click();
  const form = h.node("[data-support-follow-up-reply]");
  assert.equal(form.hidden, false);
  assert.equal(h.node("[data-support-reply]").hidden, true);
  form.elements.body.value = "추가 답변";
  form.events.submit({preventDefault() {}});
  await tick();
  const write = h.calls.find(({options}) => options.method === "POST");
  assert.equal(write.url, "/api/admin/support/inquiries/42/follow-up/reply");
  assert.equal(write.options.headers["X-Checkout-Account"], "operator");
  assert.equal(form.hidden, true);
  assert.ok(h.node("[data-support-detail]").children.some(node => node.textContent === "추가 답변"));
});

test("추가 질문 응답이 오는 동안 계정이 바뀌면 입력과 이전 문의를 지운다", async () => {
  const detail = {id: 42, title: "합성 문의", body: "본문", status: "ANSWERED", replyBody: "최초 답변"};
  let checkoutAccount = "owner", finish;
  const h = harness((url, options) => options.method === "POST"
    ? new Promise(resolve => { finish = resolve; }) : {ok: true, data: detail}, "?inquiryId=42",
  () => ({authenticated: true, checkoutAccount}));
  await tick();
  const form = h.node("[data-support-follow-up]");
  form.elements.body.value = "이전 계정 입력";
  form.events.submit({preventDefault() {}});
  await tick();
  checkoutAccount = "other";
  finish({ok: true, data: {...detail, followUp: {question: "이전 계정 입력"}}});
  await tick();
  assert.equal(form.elements.body.value, "");
  assert.equal(h.node("[data-support-detail]").children.length, 0);
  assert.equal(h.node("[data-support-private]").hidden, true);
});

test("잘못된 사진은 전송하지 않고 제목과 본문을 유지하며 제거 후 JSON으로 접수한다", async () => {
  const h = harness(() => ({ok: true, data: {id: 1, status: "PENDING"}}));
  await tick();
  const {title, body, photo} = h.form.elements;
  title.value = "파손";
  body.value = "도착 상태";
  for (const file of [{size: 2097153, type: "image/jpeg"}, {size: 4, type: "image/gif"}]) {
    photo.files = [file];
    photo.events.change();
    h.submit();
    await tick();
    assert.ok(h.node("[data-support-photo-feedback]").textContent);
    assert.equal(h.node("[data-support-photo-preview]").hidden, true);
    assert.equal(h.calls.some(c => c.options.method === "POST"), false);
    assert.equal(title.value, "파손");
    assert.equal(body.value, "도착 상태");
  }
  h.node("[data-support-photo-remove]").events.click();
  h.submit();
  await tick();
  const write = h.calls.find(c => c.options.method === "POST");
  assert.deepEqual(JSON.parse(write.options.body), {title: "파손", body: "도착 상태", orderId: null});
});

test("사진 미리보기와 실패 후 같은 제출 키 재시도, 변경 시 새 키와 URL 해제", async () => {
  const h = harness(() => ({ok: false, status: 500, error: "저장 실패"}));
  await tick();
  const {title, body, photo} = h.form.elements;
  title.value = "배송";
  body.value = "사진 확인";
  const preview = h.node("[data-support-photo-preview]");
  for (const step of [1, 2, 3]) {
    if (step !== 2) {
      photo.files = [new Blob([String(step)], {type: "image/png"})];
      photo.events.change();
    }
    assert.equal(preview.src, "blob:fixture");
    h.submit();
    await tick();
    assert.equal(title.value, "배송");
    assert.equal(body.value, "사진 확인");
    assert.equal(photo.disabled, false);
    assert.equal(h.node("[data-support-status]").textContent, "저장 실패");
  }
  const writes = h.calls.filter(c => c.options.method === "POST");
  assert.deepEqual(writes.map(c => c.options.headers["Idempotency-Key"]), ["key-1", "key-1", "key-2"]);
  const payload = writes[0].options.body;
  assert.equal(payload.get("photo").type, "image/png");
  assert.equal(JSON.parse(await payload.get("inquiry").text()).title, "배송");
  h.node("[data-support-photo-remove]").events.click();
  assert.equal(preview.hidden, true);
  assert.equal(h.revoked.length, 2);
});

test("회원과 운영자는 상세에서만 사진을 열고 화면 이탈 시 URL을 해제한다", async () => {
  for (const admin of [false, true]) {
    const h = harness(url => url.endsWith("/attachment")
      ? {ok: true, blob: async () => new Blob(["data"], {type: "image/jpeg"})}
      : {ok: true, data: {id: 42, title: "문의", status: "PENDING", hasAttachment: true}},
      admin ? "" : "?inquiryId=42", () => ({authenticated: true, checkoutAccount: "fixture", admin}), admin);
    await tick();
    if (admin) await h.node("[data-support-list]").children[0].children[0].events.click();
    const [button, image] = h.node("[data-support-detail]").children[3].children;
    assert.equal(image.hidden, true);
    await button.events.click();
    const call = h.calls.find(c => c.url.endsWith("/attachment"));
    assert.equal(call.url, (admin ? "/api/admin" : "/api") + "/support/inquiries/42/attachment");
    assert.equal(call.options.cache, "no-store");
    assert.equal(image.hidden, false);
    await button.events.click();
    assert.equal(image.hidden, true);
    await button.events.click();
    h.events.pagehide();
    assert.equal(h.revoked.length, 2);
    assert.equal(h.node("[data-support-detail]").children.length, 0);
  }
});
