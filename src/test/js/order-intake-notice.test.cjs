const assert = require("node:assert/strict");
const fs = require("node:fs");
const {test} = require("node:test");
const vm = require("node:vm");

const script = fs.readFileSync("src/main/resources/static/script.js", "utf8");
const code = script.slice(script.indexOf("function initOrderIntakeNotice"), script.indexOf("async function initProductDetail"));
const settle = () => new Promise(resolve => setImmediate(resolve));

function fixture() {
  const requests = [];
  const retry = {addEventListener() {}};
  const status = {};
  const notice = {querySelector: selector => selector === "[data-order-intake-retry]" ? retry : status};
  const purchase = {disabled: true};
  const context = {
    AbortController,
    ordersApi: {intakeStatus: "/api/orders/intake-status"},
    orderIntakePausedMessage: "현재 새 주문 접수가 일시 중지되었습니다.",
    document: {body: {}},
    window: {setTimeout, clearTimeout, addEventListener() {}},
    fetch: (url, options) => new Promise((resolve, reject) => {
      requests.push({url, options, resolve, reject});
    }),
    readJson: response => response.body,
  };
  vm.runInNewContext(code, context);
  const refresh = context.initOrderIntakeNotice({querySelector: () => notice}, purchase,
    allowed => { purchase.disabled = !allowed; });
  return {requests, refresh, notice, status, purchase};
}

function respond(request, acceptingNewOrders) {
  request.resolve({ok: true, body: {data: {acceptingNewOrders}}});
}

test("an invalid first response leaves checkout available and offers a status recheck", async () => {
  const ui = fixture();
  assert.equal(ui.purchase.disabled, true);
  assert.equal(ui.requests[0].url, "/api/orders/intake-status");
  assert.equal(ui.requests[0].options.cache, "no-store");
  assert.equal(ui.requests[0].options.credentials, "omit");
  respond(ui.requests[0], "false");
  await settle();

  assert.equal(ui.notice.hidden, false);
  assert.match(ui.status.textContent, /주문서에서 확인/);
  assert.equal(ui.purchase.disabled, false);
});

test("a confirmed pause survives lookup failure until explicitly reopened", async () => {
  const ui = fixture();
  respond(ui.requests[0], false);
  await settle();
  assert.equal(ui.purchase.disabled, true);

  const failed = ui.refresh();
  ui.requests[1].reject(new Error("fixture unavailable"));
  await failed;
  assert.match(ui.status.textContent, /다시 확인/);
  assert.equal(ui.purchase.disabled, true);

  const reopened = ui.refresh();
  respond(ui.requests[2], true);
  await reopened;
  assert.equal(ui.notice.hidden, true);
  assert.equal(ui.purchase.disabled, false);
});

test("a superseded response cannot overwrite the newest confirmed state", async () => {
  const ui = fixture();
  const newest = ui.refresh();
  assert.equal(ui.requests[0].options.signal.aborted, true);
  respond(ui.requests[1], false);
  await newest;
  respond(ui.requests[0], true);
  await settle();

  assert.equal(ui.notice.hidden, false);
  assert.equal(ui.purchase.disabled, true);
});
