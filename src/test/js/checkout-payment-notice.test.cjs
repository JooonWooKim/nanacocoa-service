const assert = require("node:assert/strict");
const fs = require("node:fs");
const {test} = require("node:test");
const vm = require("node:vm");

const script = fs.readFileSync("src/main/resources/static/script.js", "utf8");
const code = script.slice(script.indexOf("function initCheckoutPaymentNotice"), script.indexOf("async function fetchTossPaymentClientKey"));
const settle = () => new Promise(resolve => setImmediate(resolve));

function fixture() {
  const requests = [];
  const handlers = {};
  const timers = new Map();
  const document = {body: {}};
  document.activeElement = document.body;
  const retry = {
    addEventListener: (event, listener) => { handlers[event] = listener; },
    focus: () => { document.activeElement = retry; },
  };
  const submitButton = {focus: () => { document.activeElement = submitButton; }};
  const notice = {};
  const status = {};
  let acceptingOrders = true;
  let paymentAllowed;
  const render = () => { submitButton.disabled = !(acceptingOrders && paymentAllowed); };
  const context = {
    AbortController,
    document,
    window: {
      addEventListener: (event, listener) => { handlers[event] = listener; },
      setTimeout(callback, delay) {
        const timer = Symbol();
        timers.set(timer, {callback, delay});
        return timer;
      },
      clearTimeout: timer => timers.delete(timer),
    },
    paymentsApi: {checkoutStatus: "/api/payments/checkout-status"},
    readJson: response => response.body,
    fetch: (url, options) => new Promise((resolve, reject) => {
      requests.push({url, options, resolve, reject});
    }),
  };
  vm.runInNewContext(code, context);
  context.initCheckoutPaymentNotice({notice, status, retry, submitButton, checkoutLocked: () => false,
    setPaymentAllowed(allowed) { paymentAllowed = allowed; render(); }});
  return {requests, handlers, timers, document, retry, submitButton, notice, status,
    stopIntake() { acceptingOrders = false; render(); }};
}

function respond(request, paymentConfigured) {
  request.resolve({ok: true, body: {data: {paymentConfigured}}});
}

test("checkout waits for one anonymous, uncached status request and keeps malformed initial responses recoverable", async () => {
  const ui = fixture();
  assert.equal(ui.submitButton.disabled, true);
  assert.equal(ui.retry.disabled, true);
  assert.equal(ui.requests[0].url, "/api/payments/checkout-status");
  assert.equal(ui.requests[0].options.cache, "no-store");
  assert.equal(ui.requests[0].options.credentials, "omit");
  await ui.handlers.click();
  assert.equal(ui.requests.length, 1);
  respond(ui.requests[0], "false");
  await settle();
  assert.equal(ui.submitButton.disabled, false);
  assert.equal(ui.retry.disabled, false);
  assert.match(ui.status.textContent, /결제 시 다시 확인/);
});

test("a confirmed pause survives failure and a successful recheck restores focus without submitting", async () => {
  const ui = fixture();
  respond(ui.requests[0], false);
  await settle();
  assert.equal(ui.submitButton.disabled, true);
  assert.match(ui.status.textContent, /결제를 이용할 수 없습니다/);

  ui.retry.focus();
  const unavailable = ui.handlers.click();
  ui.requests[1].reject(new Error("fixture unavailable"));
  await unavailable;
  assert.equal(ui.submitButton.disabled, true);
  assert.match(ui.status.textContent, /중지된 상태/);

  const available = ui.handlers.click();
  respond(ui.requests[2], true);
  await available;
  assert.equal(ui.submitButton.disabled, false);
  assert.equal(ui.notice.hidden, true);
  assert.equal(ui.document.activeElement, ui.submitButton);
  assert.equal(ui.requests.length, 3);
});

test("timeout aborts the request and a late response cannot confirm availability", async () => {
  const ui = fixture();
  const [timer] = ui.timers.values();
  assert.equal(timer.delay, 5000);
  timer.callback();
  assert.equal(ui.requests[0].options.signal.aborted, true);
  respond(ui.requests[0], false);
  await settle();
  assert.equal(ui.submitButton.disabled, false);
  assert.match(ui.status.textContent, /결제 시 다시 확인/);
  assert.equal(ui.timers.size, 0);
});

test("a restored checkout ignores abandoned responses and keeps a separate intake block", async () => {
  const ui = fixture();
  ui.stopIntake();
  ui.handlers.pagehide();
  assert.equal(ui.requests[0].options.signal.aborted, true);
  ui.handlers.pageshow({persisted: true});
  respond(ui.requests[1], true);
  await settle();
  respond(ui.requests[0], false);
  await settle();
  assert.equal(ui.notice.hidden, true);
  assert.equal(ui.submitButton.disabled, true);
});
