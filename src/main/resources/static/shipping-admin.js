const shippingEndpoint = "/api/admin/shipping/orders";
const shippingSearch = document.getElementById("shipping-search");
const shippingMessage = document.getElementById("shipping-message");
const shippingContent = document.getElementById("shipping-content");
const shippingRetry = document.getElementById("shipping-retry");
const shippingLogin = document.getElementById("shipping-login");
const shippingFeedback = document.getElementById("shipping-feedback");
const shippingListFeedback = document.getElementById("shipping-list-feedback");
const shippingDetailFeedback = document.getElementById("shipping-detail-feedback");
const shippingDialog = document.getElementById("shipping-detail");
const shippingDetailTitle = document.getElementById("shipping-detail-title");
const shippingDetailContent = document.getElementById("shipping-detail-content");
const shippingClose = document.getElementById("shipping-close");
const shippingActions = {
  SHIP: "출고 등록", CORRECT_TRACKING: "송장 정정", DELIVER: "배송 완료",
  VERIFY_UNSHIPPED: "과거 주문 미출고 확인", IMPORT_SHIPPED: "과거 출고 기록 등록",
  IMPORT_DELIVERED: "과거 배송 완료 기록 등록",
};
const shippingOrderLabels = {
  CREATED: "미결제", PAYMENT_PENDING: "결제 확인 중", PAID: "결제 완료", CANCELED: "주문 취소",
};
const shippingPaymentLabels = {
  UNPAID: "미결제", PENDING: "결제 확인 중", SUCCESS: "결제 완료",
  FAILED: "결제 실패", CANCELLATION_PENDING: "취소 확인 중", CANCELED: "결제 취소 완료",
};

let shippingPage = 0;
let currentShippingOrder;
let shippingDetailOpener;
let shippingFilters = new URLSearchParams(new FormData(shippingSearch));
let pendingShippingView;
let pendingShippingSave;
let shippingListNeedsRefresh = false;
const shippingRowButtons = new Map();

function shippingElement(parent, tag, text) {
  const element = document.createElement(tag);
  if (text !== undefined) element.textContent = text;
  parent.append(element);
  return element;
}

function shippingButton(parent, text, action) {
  const button = shippingElement(parent, "button", text);
  button.type = "button";
  button.addEventListener("click", action);
  return button;
}

function shippingFields(parent, fields) {
  const list = shippingElement(parent, "dl");
  list.className = "shipping-fields";
  for (const [label, value] of fields) {
    shippingElement(list, "dt", label);
    shippingElement(list, "dd", value ?? "정보 없음");
  }
}

function shippingSummaryFields(order) {
  return [
    ["주문 상태", shippingOrderLabels[order.orderStatus]],
    ["결제 상태", shippingPaymentLabels[order.paymentStatus]],
    ["배송 상태", shippingLabels[order.shippingStatus]],
    ["출고 시각", displayShippingTime(order.shippedAt)],
  ];
}

function showShippingError(status) {
  if (status === 401 || status === 403) {
    clearShippingCsv();
    pendingShippingView?.abort();
    shippingContent.replaceChildren();
    shippingDetailContent.replaceChildren();
    shippingDetailTitle.textContent = "배송 상세";
    shippingRowButtons.clear();
    if (shippingDialog.open) shippingListNeedsRefresh = true;
  }
  shippingLogin.hidden = status !== 401 && status !== 403;
  shippingMessage.textContent = status === 401 ? "로그인 후 배송 정보를 조회해 주세요."
    : status === 403 ? "관리자 권한 또는 세션을 확인해 주세요."
    : status === 404 ? "주문을 찾을 수 없습니다."
    : "배송 정보를 불러오지 못했습니다. 다시 시도해 주세요.";
  shippingRetry.hidden = false;
}

function focusShippingOrder(orderId) {
  (shippingRowButtons.get(orderId) ?? shippingSearch.elements.orderNumber).focus();
}

async function loadShippingView({ orderId, page = shippingPage, restoreOrderFocus } = {}) {
  if (pendingShippingSave) return;
  pendingShippingView?.abort();
  const request = new AbortController();
  pendingShippingView = request;
  currentShippingOrder = orderId;
  shippingPage = page;
  shippingRetry.hidden = true;
  shippingLogin.hidden = true;
  if (orderId) {
    shippingDetailTitle.textContent = orderId;
    shippingDetailFeedback.append(shippingFeedback);
    shippingDetailContent.replaceChildren();
  } else {
    shippingContent.replaceChildren();
    shippingRowButtons.clear();
  }
  shippingMessage.textContent = "배송 정보를 조회하고 있습니다.";
  const filters = new URLSearchParams(shippingFilters);
  filters.set("page", page);
  const endpoint = orderId ? `${shippingEndpoint}/${encodeURIComponent(orderId)}` : `${shippingEndpoint}?${filters}`;
  try {
    const response = await requestAuth(endpoint, { cache: "no-store", signal: request.signal });
    if (request.signal.aborted) return;
    if (!response.ok) {
      showShippingError(response.status);
      return;
    }
    const { data } = await response.json();
    if (request.signal.aborted) return;
    shippingMessage.textContent = "";
    if (orderId) renderShippingDetail(data);
    else renderShippingList(data);
  } catch {
    if (!request.signal.aborted) showShippingError();
  } finally {
    if (restoreOrderFocus && !request.signal.aborted && document.activeElement === document.body) {
      focusShippingOrder(restoreOrderFocus);
    }
  }
}

function openShippingOrder(orderId, opener) {
  shippingDetailOpener = opener;
  void loadShippingView({ orderId });
  shippingDialog.showModal();
}

function shippingBadge(parent, text, tone) {
  const badge = shippingElement(parent, "span", text ?? "정보 없음");
  badge.className = `badge bg-${tone}-lt`;
}

function renderShippingList(data) {
  if (!data.orders.length) shippingMessage.textContent = "조회 조건에 맞는 주문이 없습니다.";
  const scroll = shippingElement(shippingContent, "div");
  scroll.className = "table-responsive";
  scroll.tabIndex = 0;
  scroll.setAttribute("aria-label", "배송 주문 표");
  const table = shippingElement(scroll, "table");
  table.className = "table table-vcenter card-table table-hover text-nowrap";
  const heading = shippingElement(table.createTHead(), "tr");
  for (const label of ["주문 번호", "배송 상태", "주문 상태", "결제 상태", "출고 시각"]) {
    shippingElement(heading, "th", label).scope = "col";
  }
  const body = table.createTBody();
  const shippingTones = { PREPARING: "blue", ON_HOLD: "orange", SHIPPED: "azure", DELIVERED: "green", CANCELED: "red" };
  for (const order of data.orders) {
    const row = body.insertRow();
    const button = shippingButton(row.insertCell(), order.orderId, () => openShippingOrder(order.orderId, button));
    button.className = "btn btn-link p-0 fw-semibold";
    button.setAttribute("aria-haspopup", "dialog");
    shippingRowButtons.set(order.orderId, button);
    shippingBadge(row.insertCell(), shippingLabels[order.shippingStatus], shippingTones[order.shippingStatus] ?? "secondary");
    shippingBadge(row.insertCell(), shippingOrderLabels[order.orderStatus], "secondary");
    shippingBadge(row.insertCell(), shippingPaymentLabels[order.paymentStatus], order.paymentStatus === "SUCCESS" ? "green" : "secondary");
    row.insertCell().textContent = displayShippingTime(order.shippedAt) ?? "—";
  }
  const nav = shippingElement(shippingContent, "nav");
  nav.className = "card-footer d-flex flex-wrap justify-content-end align-items-center gap-2";
  nav.setAttribute("aria-label", "배송 주문 페이지");
  const previous = shippingButton(nav, "이전", () => loadShippingView({ page: data.page - 1 }));
  previous.className = "btn btn-outline-secondary btn-sm";
  previous.disabled = data.page === 0;
  shippingElement(nav, "span", `${data.page + 1} 페이지`).className = "text-secondary";
  const next = shippingButton(nav, "다음", () => loadShippingView({ page: data.page + 1 }));
  next.className = "btn btn-outline-secondary btn-sm";
  next.disabled = !data.hasNext;
}

function renderShippingDetail(detail) {
  shippingDetailContent.replaceChildren();
  const summary = shippingElement(shippingDetailContent, "div");
  summary.className = "d-grid gap-4";
  if (detail.holdReason) {
    shippingElement(summary, "p", detail.holdReason).className = "alert alert-warning mb-0";
  }
  const information = shippingElement(summary, "section");
  shippingElement(information, "h3", "배송 정보");
  shippingFields(information, [
    ...shippingSummaryFields(detail.order),
    ["택배사", detail.tracking.carrierName], ["송장", detail.tracking.trackingNumber],
    ["배송 완료 시각", displayShippingTime(detail.tracking.deliveredAt)],
    ["수령인", detail.recipientName], ["연락처", detail.phoneNumber],
    ["배송지", detail.shippingAddress], ["배송 요청사항", detail.customerRequest],
  ]);
  const products = shippingElement(summary, "section");
  shippingElement(products, "h3", "품목");
  const items = shippingElement(products, "ul");
  items.className = "list-group";
  for (const item of detail.items) {
    shippingElement(items, "li", `${item.productName} × ${item.quantity}`).className = "list-group-item";
  }
  if (detail.actions.length) renderShippingActions(summary, detail);
  const changes = shippingElement(summary, "section");
  shippingElement(changes, "h3", "배송 이력");
  const history = shippingElement(changes, "ol");
  history.className = "list-unstyled shipping-history mb-0";
  if (!detail.history.length) shippingElement(history, "li", "기록 없음").className = "text-secondary";
  for (const event of detail.history) {
    const row = shippingElement(history, "li");
    shippingElement(row, "strong", shippingActions[event.action]).className = "d-block mb-2";
    shippingFields(row, [
      ["상태", `${shippingLabels[event.previousStatus]} → ${shippingLabels[event.nextStatus]}`],
      ["정정 전 택배사·송장", [event.previousCarrier, event.previousTracking].filter(Boolean).join(" ") || null],
      ["기록된 택배사·송장", [event.nextCarrier, event.nextTracking].filter(Boolean).join(" ") || null],
      ["담당자 번호", event.operatorId], ["기록 시각", displayShippingTime(event.recordedAt)], ["사유", event.reason],
    ]);
  }
}

function shippingControl(parent, tag, label, id) {
  const field = shippingElement(parent, "div");
  field.className = "mb-3";
  const caption = shippingElement(field, "label", label);
  caption.className = "form-label";
  caption.htmlFor = id;
  const control = shippingElement(field, tag);
  control.id = id;
  control.className = tag === "select" ? "form-select" : "form-control";
  return control;
}

function renderShippingActions(card, detail) {
  const form = shippingElement(card, "form");
  form.className = "border rounded p-3";
  shippingElement(form, "h3", "배송 처리");
  const action = shippingControl(form, "select", "처리", "shipping-action");
  for (const value of detail.actions) shippingElement(action, "option", shippingActions[value]).value = value;
  const tracking = shippingElement(form, "div");
  const carrier = shippingControl(tracking, "select", "택배사", "shipping-carrier");
  shippingElement(carrier, "option", "택배사 선택").value = "";
  for (const option of detail.carriers) shippingElement(carrier, "option", option.name).value = option.code;
  carrier.value = detail.carrierCode || "";
  const number = shippingControl(tracking, "input", "송장 번호", "shipping-tracking-number");
  number.maxLength = 64;
  number.value = detail.tracking.trackingNumber || "";
  const shippedAt = shippingControl(form, "input", "확인된 출고 시각", "shipping-shipped-at");
  shippedAt.type = "datetime-local";
  const deliveredAt = shippingControl(form, "input", "확인된 배송 완료 시각", "shipping-delivered-at");
  deliveredAt.type = "datetime-local";
  const reason = shippingControl(form, "textarea", "처리 사유", "shipping-reason");
  reason.maxLength = 500;
  reason.required = true;
  const submit = shippingElement(form, "button", "저장");
  submit.type = "submit";
  submit.className = "btn btn-primary";
  const hint = shippingElement(form, "p");
  hint.className = "text-secondary small mt-2 mb-0";

  function updateFields() {
    const importing = action.value.startsWith("IMPORT_");
    const needsTracking = importing || ["SHIP", "CORRECT_TRACKING"].includes(action.value);
    tracking.hidden = !needsTracking;
    carrier.required = number.required = needsTracking;
    shippedAt.required = importing;
    shippedAt.parentElement.hidden = !importing;
    deliveredAt.required = action.value === "IMPORT_DELIVERED";
    deliveredAt.parentElement.hidden = !deliveredAt.required;
    const carrierUnavailable = needsTracking && !detail.carriers.length;
    submit.disabled = pendingShippingSave === form || carrierUnavailable;
    submit.textContent = shippingActions[action.value];
    hint.textContent = carrierUnavailable ? "운영 택배사 설정이 필요합니다."
      : action.value === "SHIP" ? "포장한 주문은 출고 등록이 확인된 뒤 택배사에 인계해 주세요." : "";
  }
  let lastPayload;
  let requestKey;
  action.addEventListener("change", updateFields);
  updateFields();
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (pendingShippingSave) return;
    const payload = {
      action: action.value, revision: detail.revision, reason: reason.value.trim(),
      carrierCode: carrier.required ? carrier.value : null,
      trackingNumber: number.required ? number.value.trim() : null,
      shippedAt: shippedAt.required ? shippedAt.value : null,
      deliveredAt: deliveredAt.required ? deliveredAt.value : null,
    };
    if (!payload.reason || (number.required && !payload.trackingNumber)) {
      shippingMessage.textContent = "송장 번호와 처리 사유를 확인해 주세요.";
      return;
    }
    const serialized = JSON.stringify(payload);
    if (serialized !== lastPayload) {
      requestKey = crypto.randomUUID();
      lastPayload = serialized;
    }
    pendingShippingSave = form;
    shippingListNeedsRefresh = true;
    submit.disabled = true;
    shippingClose.disabled = true;
    shippingRetry.disabled = true;
    shippingMessage.textContent = "배송 정보를 저장하고 있습니다.";
    try {
      const response = await requestAuth(`${shippingEndpoint}/${encodeURIComponent(detail.order.orderId)}`, {
        method: "POST",
        body: JSON.stringify({ ...payload, requestKey }),
      });
      if (!form.isConnected || !shippingDialog.open) return;
      if (response.status === 401 || response.status === 403) {
        showShippingError(response.status);
        return;
      }
      const body = await readJson(response);
      if (!form.isConnected || !shippingDialog.open) return;
      if (!response.ok) {
        shippingMessage.textContent = body?.error || "저장할 수 없습니다. 입력을 확인해 주세요.";
        if (response.status === 409) shippingRetry.hidden = false;
        return;
      }
      shippingRetry.hidden = true;
      shippingMessage.textContent = "배송 정보를 저장했습니다.";
      renderShippingDetail(body.data);
      shippingDetailTitle.focus();
    } catch (error) {
      if (form.isConnected && shippingDialog.open) {
        shippingMessage.textContent = error.message || "저장 결과를 확인할 수 없습니다. 다시 조회하거나 같은 입력으로 재시도해 주세요.";
        shippingRetry.hidden = false;
      }
    } finally {
      if (pendingShippingSave === form) {
        pendingShippingSave = undefined;
        shippingClose.disabled = false;
        shippingRetry.disabled = false;
        if (form.isConnected) updateFields();
      }
    }
  });
}

shippingSearch.addEventListener("submit", (event) => {
  event.preventDefault();
  shippingFilters = new URLSearchParams(new FormData(shippingSearch));
  loadShippingView({ page: 0 });
});
shippingClose.addEventListener("click", () => shippingDialog.close());
shippingDialog.addEventListener("cancel", (event) => {
  if (shippingClose.disabled) event.preventDefault();
});
shippingDialog.addEventListener("close", () => {
  if (!currentShippingOrder || shippingDialog.open) return;
  const orderId = currentShippingOrder;
  const opener = shippingDetailOpener;
  currentShippingOrder = undefined;
  shippingDetailOpener = undefined;
  pendingShippingView?.abort();
  shippingDetailContent.replaceChildren();
  shippingListFeedback.append(shippingFeedback);
  shippingMessage.textContent = "";
  shippingRetry.hidden = true;
  shippingLogin.hidden = true;
  if (shippingListNeedsRefresh) {
    shippingListNeedsRefresh = false;
    void loadShippingView({ restoreOrderFocus: orderId });
  } else if (opener?.isConnected) {
    opener.focus();
  } else {
    focusShippingOrder(orderId);
  }
});
shippingRetry.addEventListener("click", () => loadShippingView({ orderId: currentShippingOrder }));
const clearShippingCsv = initShippingCsv(openShippingOrder, showShippingError, () => {
  if (shippingDialog.open) shippingListNeedsRefresh = true;
  else void loadShippingView();
});
window.addEventListener("pagehide", () => {
  clearShippingCsv();
  shippingDetailOpener = undefined;
  pendingShippingView?.abort();
  pendingShippingSave = undefined;
  currentShippingOrder = undefined;
  shippingListNeedsRefresh = false;
  shippingClose.disabled = false;
  shippingRetry.disabled = false;
  shippingDialog.close();
  shippingDetailContent.replaceChildren();
  shippingContent.replaceChildren();
  shippingRowButtons.clear();
  shippingListFeedback.append(shippingFeedback);
});
window.addEventListener("pageshow", (event) => {
  if (event.persisted) loadShippingView();
});
loadShippingView();
