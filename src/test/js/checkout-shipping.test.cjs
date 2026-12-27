const {test} = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const source = require("node:fs").readFileSync("src/main/resources/static/script.js", "utf8");
const slice = (start, end) => source.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)));
const helpers = slice("function shippingFeeFor(", "function initCheckoutPaymentNotice");
const terms = {shippingFee: 3000, freeShippingThresholdWon: 100000, acceptingNewOrders: true};

test("인증 배송비 응답은 양의 안전한 정수와 미설정만 허용한다", async () => {
  const ctx = {ordersApi: {}, requestAuth: async () => ({ok:true}), readJson: async () => ({data:ctx.data}),
    checkoutApiError: (_, message) => message};
  vm.runInNewContext(helpers, ctx);
  for (const value of [undefined, null, 1, 100000, Number.MAX_SAFE_INTEGER]) {
    ctx.data = {...terms, freeShippingThresholdWon:value};
    const result = await ctx.fetchCheckoutTerms();
    assert.equal(result.freeShippingThresholdWon, value ?? null);
    assert.equal(ctx.shippingFeeFor(100000, result), value != null && value <= 100000 ? 0 : 3000);
  }
  for (const value of [0, -1, 1.5, "100000", Number.MAX_SAFE_INTEGER + 1]) {
    ctx.data = {...terms, freeShippingThresholdWon:value};
    await assert.rejects(ctx.fetchCheckoutTerms(), /배송비/);
  }
});

function fixture(cartSelection = null) {
  const ctx = {cartSelection, checkoutTerms:terms, product:{price:50000}, quantityInput:{value:"1"},
    orderTotal:{}, lineTotal:{}, subtotal:{}, submitButton:{}, shippingGuide:{}, shippingFeeAmount:{},
    formatPrice: n => n.toLocaleString("ko-KR") + "원", renderCheckoutAvailability(){},
    clearPurchaseConsent(){ctx.consent = false;}, shippingFee:undefined, acceptingNewOrders:true};
  vm.runInNewContext(helpers + slice("  function applyCheckoutTerms(", "  intakeRetry.addEventListener")
    + slice("  function readQuantity() {\n    const quantity = Number(quantityInput.value);", "  function selectedCustomerRequest()"), ctx);
  return ctx;
}

test("바로 구매 수량과 기준 변경 시 배송비·버튼·동의가 함께 갱신된다", () => {
  const ctx = fixture();
  ctx.renderOrderTotal();
  assert.equal(ctx.orderTotal.textContent, "53,000원");
  assert.match(ctx.shippingGuide.textContent, /100,000원 이상/);
  ctx.consent = true;
  ctx.setQuantity(2);
  assert.equal(ctx.consent, false);
  assert.equal(ctx.shippingFee, 0);
  assert.equal(ctx.shippingFeeAmount.textContent, "무료배송");
  assert.equal(ctx.submitButton.textContent, "100,000원 결제하기");
  ctx.consent = true;
  ctx.applyCheckoutTerms({...terms, freeShippingThresholdWon:null});
  assert.equal(ctx.consent, false);
  assert.equal(ctx.shippingGuide.hidden, true);
  assert.equal(ctx.shippingFee, 3000);
  assert.equal(ctx.orderTotal.textContent, "103,000원");
  ctx.consent = true;
  ctx.renderOrderTotal();
  assert.equal(ctx.consent, true);
});

test("장바구니는 배송비 제외 선택 합계와 재확인한 단가로 판정한다", () => {
  const items = [{expectedUnitPrice:41000,quantity:2}, {expectedUnitPrice:17999,quantity:1}];
  const ctx = fixture({items});
  ctx.renderOrderTotal();
  assert.equal(ctx.orderTotal.textContent, "102,999원");
  ctx.consent = true;
  items[1].expectedUnitPrice = 18001;
  ctx.renderOrderTotal();
  assert.equal(ctx.shippingFee, 0);
  assert.equal(ctx.orderTotal.textContent, "100,001원");
  assert.equal(ctx.consent, false);
});
