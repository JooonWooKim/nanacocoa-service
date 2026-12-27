const assert = require("node:assert/strict");
const {randomUUID} = require("node:crypto");

const origin = "http://127.0.0.1:18082";
const fixturePassword = "E2eFixture123!";
const signup = {
  email: `signup-${randomUUID()}@example.test`, password: "가".repeat(71) + "끝",
  name: "가상 구매자", address: "가상 테스트로 1", phoneNumber: "010-0000-0000", emailReceiveConsent: "N",
};
const shippingFee = Number(process.env.MVP_E2E_SHIPPING_FEE_WON || 0);
const verifyThreshold = process.env.MVP_E2E_FREE_THRESHOLD_WON === "100000";
const staleFee = shippingFee > 0 ? shippingFee - 1 : null;
const verifyNotifications = process.env.MVP_E2E_VERIFY_NOTIFICATIONS === "true";
const scenarios = ["required-consent", "cart-signup-return", "signup", "login", "direct-purchase", "saved-address", "cart-purchase", "order-ownership", "fulfillment-refund"];
const won = amount => `${amount.toLocaleString("ko-KR")}원`;

async function get(client, path) {
  const response = await client.get(path);
  assert.equal(response.status(), 200, "조회 응답 상태");
  return (await response.json()).data;
}

async function post(client, path, data, headers = {}) {
  const csrf = await get(client, "/api/auth/csrf");
  return client.post(path, {data, headers: {...headers, [csrf.headerName]: csrf.token}});
}

async function loginFixture(client, role) {
  const response = await post(client, "/api/auth/login", {email: `${role}@example.test`, password: fixturePassword});
  assert.equal(response.status(), 200, "보조 합성 계정 로그인 응답");
}

function waitForPost(page, path) {
  return page.waitForResponse(response => response.request().method() === "POST" && new URL(response.url()).pathname === path);
}

async function openProduct(page, id) {
  await page.goto("/products.html");
  await page.locator(`a[href="product-detail.html?id=${id}"]`).first().click();
  await page.locator("[data-buy-button]:enabled").waitFor();
}

async function pay(page, subtotal, quantity = 1, checkStale = false, useSaved = false) {
  await page.locator("[data-checkout-form]").waitFor();
  assert.equal(await page.locator('script[src="/e2e-sdk.js"]').count(), 1, "체크아웃 모의 SDK");
  const amount = subtotal + shippingFee;
  const initialFee = checkStale && staleFee !== null ? staleFee : shippingFee;
  const price = won(amount);
  if (checkStale && verifyThreshold) {
    await page.locator("[data-checkout-shipping-guide]").filter({hasText:"100,000원 이상"}).waitFor();
    await page.locator('[name="quantity"]').fill("3");
    assert.equal(await page.locator("[data-checkout-shipping-fee]").textContent(), "무료배송");
    assert.equal(await page.locator("[data-checkout-total]").textContent(), won(123000));
  }
  if (quantity > 1) await page.locator('[name="quantity"]').fill(String(quantity));
  await page.locator("[data-checkout-total]").filter({hasText: won(subtotal + initialFee)}).waitFor();
  assert.equal(await page.locator("[data-checkout-subtotal]").textContent(), won(subtotal), "상품 합계");
  if (useSaved) {
    await page.getByText("기본 배송지를 입력했습니다.", {exact: false}).waitFor();
    for (const [name, expected] of Object.entries({
      recipientName: signup.name, phoneNumber: signup.phoneNumber, shippingPostalCode: "54321",
      shippingAddress: "가상 배송지", shippingAddressDetail: "테스트동",
    })) {
      assert.equal(await page.locator(`[name="${name}"]`).inputValue(), expected, "저장 배송지 자동 입력");
    }
  } else {
    await page.locator('[name="recipientName"]').fill(signup.name);
    await page.locator('[name="phoneNumber"]').fill(signup.phoneNumber);
    await page.locator('[name="shippingPostalCode"]').fill("12345");
    await page.locator('[name="shippingAddress"]').fill(signup.address);
  }
  await page.locator("[data-checkout-consent-all]").check();
  if (initialFee !== shippingFee) {
    const rejected = waitForPost(page, "/api/orders");
    await page.locator("[data-order-submit]").click();
    const response = await rejected;
    assert.equal(response.status(), 409, "이전 배송비로 주문 거부");
    assert.equal((await response.json()).code, "ORDER_07");
    await page.locator("[data-checkout-total]").filter({hasText: price}).waitFor();
    assert.equal(await page.locator("[data-checkout-consent-all]").isChecked(), false, "변경 금액 다시 확인");
    await page.locator("[data-checkout-consent-all]").check();
  }
  assert.equal(await page.locator("[data-checkout-shipping-fee]").textContent(), won(shippingFee), "주문당 배송비");
  assert.equal(await page.locator("[data-checkout-total]").textContent(), price, "체크아웃 금액");
  let pendingId;
  if (useSaved) {
    // 외부 요청은 브라우저 컨텍스트에서 차단한다. 첫 다운로드 실패 후 로컬 대역으로 재시도한다.
    await page.evaluate(() => { delete window.TossPayments; });
    await page.locator("[data-order-submit]").click();
    await page.getByText(/결제 모듈을 불러오지 못했습니다/).waitFor();
    pendingId = await page.locator("[data-payment-order-id]").textContent();
    assert.equal((await get(page.request, `/api/orders/${pendingId}`)).status, "CREATED", "SDK 실패 시 승인 시작 전 상태 유지");
    await page.addScriptTag({url: "/e2e-sdk.js"});
  }
  const confirmed = waitForPost(page, "/api/payments/confirm");
  await page.locator(useSaved ? "[data-payment-retry]" : "[data-order-submit]").click();
  const response = await confirmed;
  assert.ok([200, 201].includes(response.status()), "승인 HTTP 상태");
  const payment = (await response.json()).data;
  await page.getByRole("heading", {name: "결제가 완료되었습니다.", exact: true}).waitFor();
  assert.equal(await page.locator("[data-payment-order-total]").textContent(), price, "결제 결과 화면 금액");

  const orderId = await page.locator("[data-payment-order-id]").textContent();
  assert.ok(/^[\w-]{1,64}$/.test(orderId), "결제 결과 주문 번호");
  if (useSaved) assert.equal(orderId, pendingId, "SDK 실패 후 같은 주문으로 결제");
  const detail = await get(page.request, `/api/orders/${orderId}`);
  if (useSaved) assert.equal(detail.shippingAddress, "[54321] 가상 배송지 테스트동", "주문에 저장된 배송지");
  assert.equal(detail.status, "PAID", "서버 주문 상태");
  assert.equal(detail.totalAmount, amount, "서버 최종 합계");
  assert.equal(detail.shippingFee, shippingFee, "서버에 저장된 배송비");
  assert.equal(payment.amount, amount, "승인 저장 금액");
  await page.getByRole("link", {name: "주문 상세 보기"}).click();
  await page.getByRole("heading", {name: "주문 정보", exact: true}).waitFor();

  const request = response.request();
  const replayKey = await request.headerValue("Idempotency-Key");
  assert.ok(replayKey, "원래 승인 요청의 멱등 키");
  const replay = await post(page.request, "/api/payments/confirm", request.postDataJSON(), {"Idempotency-Key": replayKey});
  assert.ok([200, 201].includes(replay.status()), "동일 승인 요청 재전송 응답");
  return {orderId, paymentId: payment.paymentId};
}

function checkPurchase(before, after, orderId, productIds) {
  const order = after.orders.find(item => item.order_id === orderId);
  assert.equal(after.orders.length, before.orders.length + 1, "한 건만 추가된 주문 수");
  assert.equal(order?.status, "PAID", "DB 주문 상태");
  assert.equal(order?.stock_state, "SOLD", "DB 판매 확정 상태");
  assert.equal(after.providerCalls[`confirm:${orderId}`], 1, "모의 제공자 승인 호출 수");
  for (const previous of before.inventory) {
    const current = after.inventory.find(item => item.id === previous.id);
    assert.equal(current.stock_quantity, previous.stock_quantity - productIds.filter(id => id === previous.id).length, "구매 수량만큼 판매 가능 재고 차감");
    assert.equal(current.reserved_quantity, previous.reserved_quantity, "예약 수량 정리");
  }
}

async function run() {
  const evidence = Object.fromEntries(scenarios.map(name => [name, {status: "SKIPPED"}]));
  let phase = "fixture";
  let fulfillmentCheck;
  let browser;
  async function check(name, exercise) {
    phase = name;
    const result = await exercise();
    evidence[name] = {status: "PASS", ...result};
    return result;
  }
  try {
    const {chromium} = require(process.env.PLAYWRIGHT_CORE_MODULE || "playwright-core");
    browser = await chromium.launch({headless: true, executablePath: process.env.CHROME_EXECUTABLE || undefined});
    const width = Number(process.env.MVP_E2E_VIEWPORT_WIDTH || 1280);
    const buyer = await browser.newContext({baseURL: origin, serviceWorkers: "block", viewport: {width, height: 900}});
    await buyer.route("**/*", route => new URL(route.request().url()).origin === origin ? route.continue() : route.abort());
    const page = await buyer.newPage();
    page.setDefaultTimeout(12_000);
    const admin = await browser.newContext({baseURL: origin});
    const other = await browser.newContext({baseURL: origin});
    await loginFixture(admin.request, "admin");
    await loginFixture(other.request, "other");
    const snapshot = () => get(admin.request, "/api/admin/e2e-snapshot");

    const catalog = await get(buyer.request, "/api/policies");
    assert.equal(catalog.signupReady, true, "테스트 전용 가입 활성화");
    const documents = catalog.documents.filter(document => document.consentMode !== "NONE");
    assert.ok(documents.length > 0 && documents.every(document => document.version === "test-v1"), "합성 약관 버전");
    await check("required-consent", async () => {
      const consents = documents.filter(document => document.documentCode !== "TERMS").map(document => ({
        documentCode: document.documentCode, version: document.version, agreed: document.consentMode === "REQUIRED",
      }));
      const rejected = await post(buyer.request, "/api/auth/signup", {...signup, consents});
      assert.equal(rejected.status(), 400, "필수 약관 누락 가입 거부");
      assert.equal((await rejected.json()).code, "COMMON_01", "가입 거부 코드");
    });
    await check("cart-signup-return", async () => {
      await openProduct(page, 2);
      await page.locator("[data-cart-button]").click();
      await page.locator("[data-login-signup]").click();
      await page.waitForURL("**/signup.html?return=product&id=2");
      await page.locator("[data-signup-login]").click();
      await page.waitForURL("**/login.html?return=product&id=2");
    });
    await check("signup", async () => {
      await page.goto("/products.html");
      await page.locator('a[href="product-detail.html?id=1"]').first().click();
      await page.locator("[data-buy-button]:enabled").click();
      await page.getByRole("link", {name: "로그인하기", exact: true}).click();
      await page.locator("[data-login-signup]").click();
      await page.locator("#signup-email").fill(signup.email);
      await page.locator("#signup-password").fill(signup.password);
      await page.locator("#signup-passwordConfirm").fill(signup.password);
      await page.locator("#signup-name").fill(signup.name);
      await page.locator("#signup-postal-code").fill("12345");
      await page.locator("#signup-basic-address").fill(signup.address);
      await page.locator("#signup-phone-middle").fill("0000");
      await page.locator("#signup-phone-last").fill("0000");
      for (const document of documents.filter(entry => entry.consentMode === "REQUIRED")) {
        await page.getByRole("checkbox", {name: `${document.title} (필수)`, exact: true}).check();
      }
      const created = waitForPost(page, "/api/auth/signup");
      await page.getByRole("button", {name: "회원가입", exact: true}).click();
      const response = await created;
      assert.equal(response.status(), 201, "신규 가입 응답");
      const payload = response.request().postDataJSON();
      assert.equal(payload.emailReceiveConsent, "N", "선택 정보 수신 거절");
      assert.equal(payload.consents.find(item => item.documentCode === "EMAIL_RECEIVE")?.agreed, false, "선택 약관 거절");
      await page.waitForURL(url => url.pathname === "/login.html" && url.searchParams.get("return") === "checkout"
        && url.searchParams.get("id") === "1");
    });
    await check("login", async () => {
      if (staleFee !== null) {
        await page.route("**/api/orders/checkout-fee", async route => {
          const response = await route.fetch();
          const json = await response.json();
          json.data.shippingFee = staleFee;
          await route.fulfill({response, json});
        }, {times: 1});
      }
      await page.locator('[name="email"]').fill(signup.email);
      await page.locator('[name="password"]').fill(signup.password);
      const loggedIn = waitForPost(page, "/api/auth/login");
      await page.getByRole("button", {name: "로그인", exact: true}).click();
      assert.equal((await loggedIn).status(), 200, "새 회원 로그인 응답");
      await page.waitForURL("**/checkout.html?id=1");
      const session = await (await page.request.get("/api/auth/session")).json();
      assert.ok(session.authenticated && session.email === signup.email, "같은 회원이 로그인한 세션");
    });

    let directId, directPaymentId, cartId;
    const directSubtotal = 82_000;
    await check("direct-purchase", async () => {
      const before = await snapshot();
      ({orderId: directId, paymentId: directPaymentId} = await pay(page, directSubtotal, 2, true));
      checkPurchase(before, await snapshot(), directId, [1, 1]);
      return {amountKRW: directSubtotal + shippingFee, mockApprovals: 1, availableStockDelta: -2, staleFeeRejected: staleFee !== null};
    });
    await check("saved-address", async () => {
      await page.goto("/shipping-addresses.html");
      await page.getByText("등록한 배송지가 없습니다.", {exact: true}).waitFor();
      await page.locator("[data-address-new]").click();
      const form = page.locator("[data-address-form]");
      for (const [name, value] of Object.entries({
        label: "배송용", recipientName: signup.name, phoneNumber: signup.phoneNumber,
        postalCode: "54321", basicAddress: "가상 배송지", detailAddress: "테스트동",
      })) await form.locator(`[name="${name}"]`).fill(value);
      const saved = waitForPost(page, "/api/members/me/shipping-addresses");
      await form.locator('button[type="submit"]').click();
      assert.ok((await saved).ok(), "기본 배송지 등록");
      await form.waitFor({state: "hidden"});
    });
    await check("cart-purchase", async () => {
      const before = await snapshot();
      for (const id of [1, 2]) {
        await openProduct(page, id);
        await page.locator("[data-cart-button]").click();
        await page.getByRole("button", {name: "장바구니 담김", exact: true}).waitFor();
      }
      await page.goto("/cart.html");
      if (verifyThreshold) {
        await page.locator("[data-cart-shipping-guide]").filter({hasText:"3,000원 · 100,000원 이상 무료배송"}).waitFor();
      }
      const first = page.getByRole("checkbox", {name: "정상 구매 선택", exact: true});
      const second = page.getByRole("checkbox", {name: "승인 확인 중 선택", exact: true});
      await first.uncheck();
      await second.uncheck();
      await first.check();
      await second.check();
      await page.locator("[data-cart-buy]").click();
      ({orderId: cartId} = await pay(page, 83_000, 1, false, true));
      checkPurchase(before, await snapshot(), cartId, [1, 2]);
      assert.equal((await get(page.request, "/api/cart")).items.length, 0, "결제 확정 후 선택한 장바구니 정리");
      return {amountKRW: 83_000 + shippingFee, sdkRetrySameOrder: true, mockApprovals: 1, availableStockDelta: -2};
    });
    await check("order-ownership", async () => {
      for (const orderId of [directId, cartId]) {
        await page.goto("/orders.html");
        await page.locator(`a[href="orders.html?page=0&orderId=${orderId}"]`).click();
        const content = page.locator("[data-order-history-content]");
        await content.getByText("결제 완료", {exact: true}).first().waitFor();
        await page.reload();
        await content.getByText(orderId, {exact: true}).waitFor();
        await content.getByText("결제 완료", {exact: true}).first().waitFor();
        assert.equal((await other.request.get(`/api/orders/${orderId}`)).status(), 404, "타 회원 주문 접근 차단");
      }
      const current = await snapshot();
      for (const orderId of [directId, cartId]) {
        assert.equal(current.providerCalls[`confirm:${orderId}`], 1, "주문 상세 재조회 후 승인 횟수");
      }
    });
    await check("fulfillment-refund", async () => {
      fulfillmentCheck = "shipment";
      const shippingPath = `/api/admin/shipping/orders/${directId}`;
      const shipping = await get(admin.request, shippingPath);
      const shipped = await post(admin.request, shippingPath, {requestKey: randomUUID(), revision: shipping.revision,
        action: "SHIP", carrierCode: "test", trackingNumber: "0012345678", reason: "가상 출고"});
      assert.equal(shipped.status(), 200);
      fulfillmentCheck = "refund";
      const requested = await post(buyer.request, `/api/orders/${directId}/return-requests`, {
        requestKey: randomUUID(), type: "RETURN", reason: "가상 반품",
      });
      assert.ok([200, 201].includes(requested.status()));
      const requestId = (await requested.json()).data.requests[0].id;
      const returnPath = `/api/admin/return-requests/${requestId}`;
      for (const action of ["APPROVE", "COLLECT", "RECEIVE", "INSPECT", "REFUND"]) {
        const detail = await get(admin.request, returnPath);
        const response = await post(admin.request, `${returnPath}/actions`, {requestKey: randomUUID(), revision: detail.revision,
          action, reason: "가상 반품 처리", ...(action === "INSPECT" ? {resellable: true, refundEligible: true} : {})});
        assert.equal(response.status(), 200, action);
      }
      const order = await get(buyer.request, `/api/orders/${directId}`);
      assert.equal(order.returns.requests[0].refundStatus, "SUCCESS");
      const payment = await get(buyer.request, `/api/payments/${directPaymentId}`);
      assert.equal(payment.status, "CANCELED");
      assert.equal(payment.amount, directSubtotal + shippingFee, "배송비를 포함한 결제 전액 취소");
      fulfillmentCheck = "buyer-order-detail";
      await page.goto(`/orders.html?orderId=${directId}`);
      await page.getByText("0012345678", {exact: true}).waitFor();
      await page.getByText("환불 완료", {exact: true}).first().waitFor();
      if (verifyNotifications) {
        fulfillmentCheck = "buyer-notification-publication";
        const types = ["PAYMENT_COMPLETED", "SHIPPED", "REFUND_COMPLETED"];
        let notifications = [];
        for (let attempt = 0; attempt < 24; attempt += 1) {
          notifications = (await get(buyer.request, "/api/notifications")).items.filter(item => item.orderId === directId);
          if (notifications.length === types.length) break;
          await new Promise(resolve => setTimeout(resolve, 500));
        }
        assert.deepEqual(notifications.map(item => item.type).sort(), types.sort(), "주문 알림 게시 완료");
        fulfillmentCheck = "buyer-notification-inbox";
        await page.goto("/notifications.html");
        for (const label of ["결제 완료", "출고 완료", "환불 완료"]) {
          const rows = page.locator("[data-notification-list] li").filter({has: page.getByRole("heading", {name: label, exact: true})})
            .filter({has: page.locator(`a[href="orders.html?orderId=${directId}"]`)});
          await rows.waitFor();
          assert.equal(await rows.count(), 1);
        }
      }
      return {refundAmountKRW: payment.amount, orderNotificationsVerified: verifyNotifications};
    });
  } catch (error) {
    evidence[phase] = {status: phase === "fixture" ? "BLOCKED" : "FAIL", error: error.name,
      ...(fulfillmentCheck ? {check: fulfillmentCheck} : {})};
    process.exitCode = 1;
  } finally {
    await browser?.close();
    console.log(JSON.stringify({environment: "commerce-e2e", scenarios: evidence}, null, 2));
  }
}

void run();
