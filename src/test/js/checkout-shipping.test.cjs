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

for (const [before, after] of [[99000, 101000], [101000, 99000]]) {
  test(`장바구니 ORDER_07 후 ${before}원 → ${after}원 재확인·동의 후 재제출`, async () => {
    const item = {itemId:7, productId:2, expectedVersion:3, quantity:2, expectedUnitPrice:before / 2};
    const ctx = fixture({items:[item]});
    const requests = [], saved = new Map();
    let submit, summary, paid, cartReads = 0;
    const element = () => ({
      children:[], append(...nodes){this.children.push(...nodes);},
      replaceWith(node){summary = node;}, setAttribute(){}, focus(){}, remove(){},
    });
    Object.assign(ctx, {
      document:{createElement:element}, productImage:{closest:() => ({after(node){summary = node;}})},
      setCheckoutProductImage(){}, cartSelectionId:"selection", messageBox:{}, setCheckoutMessage(){},
      form:{addEventListener(_, handler){submit = handler;}, reportValidity:() => ctx.consent, querySelector:element},
      canSubmitCheckout:() => true, validateShippingAddress:() => "주소", selectedCustomerRequest:() => null,
      recipientNameInput:{value:"회원"}, phoneNumberInput:{value:"010"}, submissionKey:null,
      submissionStorageKey:"key", randomUuid:() => "same-key", fetchTossPaymentClientKey:async () => "mock",
      writeCheckoutSessionValue:(key, value) => saved.set(key, value),
      fetchCheckoutTerms:async () => terms,
      cartRequest:async url => {
        assert.equal(url, "/api/cart");
        const unitPrice = (++cartReads === 1 ? before : after) / 2;
        return {items:[{itemId:7, productId:2, version:3, quantity:2, unitPrice, availability:"ON_SALE"}]};
      },
      requestSubmission:async payload => {
        if (!payload) return null;
        requests.push(payload);
        if (requests.length === 1) throw {code:"ORDER_07"};
        return {created:true, order:{canStartPayment:true}};
      },
      openSubmittedOrder:async (_, amount) => {paid = amount;},
    });
    const submitStart = source.indexOf('  form.addEventListener("submit"', source.indexOf("  function renderOrderTotal()"));
    vm.runInContext(slice("function validateCartSelection(", "async function initCartNavigation(")
      + slice("  let cartPriceConfirmation =", "  if (cartSelection && !await refreshCheckoutCart())")
      + source.slice(submitStart, source.indexOf("  guard.hidden = true;", submitStart)), ctx);
    const send = () => submit({preventDefault(){}});
    assert.ok(await ctx.refreshCheckoutCart());
    ctx.renderOrderTotal();
    ctx.consent = true;
    await send();
    assert.equal(cartReads, 2);
    assert.equal(requests[0].expectedShippingFee, before < 100000 ? 3000 : 0);
    assert.equal(ctx.consent, false);
    assert.equal(summary.children[0].children[2].textContent, ctx.formatPrice(after));
    const fee = after < 100000 ? 3000 : 0;
    assert.equal(ctx.orderTotal.textContent, ctx.formatPrice(after + fee));
    const confirm = summary.children[1].children[1];
    assert.equal(confirm.textContent, "변경 가격 확인");
    ctx.consent = true;
    await send();
    assert.equal(requests.length, 1);
    confirm.onclick();
    assert.equal(ctx.consent, false);
    assert.equal(JSON.parse(saved.get("nanacocoa.cart.selection.selection")).items[0].expectedUnitPrice, after / 2);
    ctx.consent = true;
    await send();
    assert.equal(requests.length, 2);
    assert.equal(requests[1].cartItems[0].expectedUnitPrice, after / 2);
    assert.equal(requests[1].cartItems[0].expectedVersion, 3);
    assert.equal(requests[1].expectedShippingFee, fee);
    assert.equal(paid, after + fee);
  });
}
