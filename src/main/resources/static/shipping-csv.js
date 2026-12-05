const shippingCsvColumns = ["orderId", "carrierCode", "trackingNumber"];
const shippingCsvLabels = {
  PASSED: "검사 통과", INVALID_FIELDS: "필수값 또는 주문 번호 확인", DUPLICATE_ORDER: "파일 내 중복 주문",
  UNKNOWN_CARRIER: "미등록 택배사", INVALID_TRACKING: "송장 번호 형식 오류", ORDER_NOT_FOUND: "주문 없음",
  ON_HOLD: "출고 보류", ALREADY_SHIPPED: "이미 출고됨", NOT_READY: "출고 준비 상태 아님",
};

const shippingCsvReconcileLabels = {
  MATCHED: "일치", MISMATCHED: "불일치", PREPARING: "배송 준비", ON_HOLD: "출고 보류",
  NOT_SHIPPED: "미출고", ORDER_NOT_FOUND: "주문 없음",
  DUPLICATE_ORDER: shippingCsvLabels.DUPLICATE_ORDER, INVALID_FIELDS: shippingCsvLabels.INVALID_FIELDS,
};

function parseShippingCsv(text) {
  const lines = text.replace(/^\uFEFF/, "").split(/\r\n|\n|\r/);
  function parseLine(value, rowNumber) {
    const columns = [];
    const field = /(?:"((?:[^"]|"")*)"|([^",]*))(,|$)/gy;
    while (true) {
      const match = field.exec(value);
      if (!match) throw new Error(`${rowNumber}행의 CSV 따옴표 형식을 확인해 주세요.`);
      columns.push((match[1]?.replaceAll('""', '"') ?? match[2]).trim());
      if (match[3] !== ",") return columns;
    }
  }
  const header = parseLine(lines[0], 1);
  if (header.length !== shippingCsvColumns.length || !shippingCsvColumns.every(column => header.includes(column))) {
    throw new Error("첫 행에 orderId, carrierCode, trackingNumber 열을 한 번씩 넣어 주세요.");
  }
  const rows = [];
  for (const [index, line] of lines.entries()) {
    if (index === 0 || !line.trim()) continue;
    const rowNumber = index + 1;
    const fields = parseLine(line, rowNumber);
    if (fields.length > header.length) throw new Error(`${rowNumber}행의 열 개수를 확인해 주세요.`);
    rows.push({rowNumber, ...Object.fromEntries(header.map((column, i) => [column, fields[i] ?? ""]))});
    if (rows.length > 100) throw new Error("한 번에 최대 100행까지 검사할 수 있습니다.");
  }
  if (!rows.length) throw new Error("검사할 송장 행을 입력해 주세요.");
  return rows;
}

const shippingCsvDispatchLabels = {
  READY: "등록 대기", SENDING: "등록 중", SUCCESS: "출고 등록 완료",
  CONFLICT: "주문 상태가 변경됨 · 상세 확인", FAILED: "등록 실패 · 상세 확인",
  UNKNOWN: "등록 결과 미확인",
};

async function registerShippingCsvRow(row, signal) {
  try {
    const response = await requestAuth(`/api/admin/shipping/orders/${encodeURIComponent(row.orderId)}`, {
      method: "POST", body: row.payload, signal,
    });
    if (response.ok) {
      const body = await readJson(response);
      return body?.data?.order?.orderId === row.orderId ? "SUCCESS" : "UNKNOWN";
    }
    if (response.status === 401 || response.status === 403) return "DENIED";
    if (response.status === 409) return "CONFLICT";
    return response.status === 408 || response.status >= 500 ? "UNKNOWN" : "FAILED";
  } catch (error) {
    return error.code === "CSRF_INVALID" ? "DENIED" : "UNKNOWN";
  }
}

function initShippingCsv(openOrder, showAccessError, refreshOrders) {
  const form = document.getElementById("shipping-csv-form");
  const input = document.getElementById("shipping-csv-file");
  const message = document.getElementById("shipping-csv-message");
  const output = document.getElementById("shipping-csv-results");
  const loadButtons = form.querySelectorAll("button[type=submit]");
  const dispatchForm = document.getElementById("shipping-csv-dispatch");
  const reason = document.getElementById("shipping-csv-reason");
  const register = document.getElementById("shipping-csv-register");
  const dispatchMessage = document.getElementById("shipping-csv-dispatch-message");
  let pending;
  let dispatch;
  let eligible = [];

  function updateControls() {
    const busy = Boolean(dispatch);
    input.disabled = busy;
    for (const button of loadButtons) button.disabled = busy || Boolean(pending);
    reason.disabled = busy;
    register.disabled = busy || !eligible.some(row => row.status === "READY" && row.selection.checked);
    for (const row of eligible) {
      row.selection.disabled = busy || row.status !== "READY";
      row.retry.disabled = busy;
    }
  }

  function clear() {
    pending?.abort();
    dispatch?.abort();
    pending = undefined;
    dispatch = undefined;
    eligible = [];
    output.replaceChildren();
    message.textContent = "";
    dispatchForm.reset();
    dispatchForm.hidden = true;
    dispatchMessage.hidden = true;
    dispatchMessage.textContent = "";
    updateControls();
  }

  async function registerRows(rows) {
    if (dispatch) return;
    const request = new AbortController();
    dispatch = request;
    updateControls();
    dispatchMessage.hidden = false;
    dispatchMessage.textContent = `선택한 ${rows.length}건을 등록하고 있습니다.`;
    const counts = {SUCCESS: 0, CONFLICT: 0, FAILED: 0, UNKNOWN: 0};
    for (const [index, row] of rows.entries()) {
      row.status = "SENDING";
      row.feedback.textContent = shippingCsvDispatchLabels.SENDING;
      row.retry.hidden = true;
      const status = await registerShippingCsvRow(row, request.signal);
      if (request.signal.aborted) return;
      if (status === "DENIED") {
        showAccessError(403);
        dispatchMessage.hidden = false;
        dispatchMessage.textContent = `권한을 확인할 수 없어 중단했습니다. 이번 등록 완료 ${counts.SUCCESS}건 · 등록 실패 ${counts.CONFLICT + counts.FAILED}건 · 결과 미확인 ${counts.UNKNOWN}건 · 중단 ${rows.length - index}건`;
        return;
      }
      counts[status]++;
      row.status = status;
      row.feedback.textContent = shippingCsvDispatchLabels[status];
      row.retry.hidden = status !== "UNKNOWN";
    }
    dispatch = undefined;
    updateControls();
    dispatchMessage.textContent = `등록 완료 ${counts.SUCCESS}건 · 등록 실패 ${counts.CONFLICT + counts.FAILED}건 · 결과 미확인 ${counts.UNKNOWN}건`;
    if (counts.SUCCESS) refreshOrders();
  }

  function resultTable(label, columns) {
    const scroll = shippingElement(output, "div");
    scroll.className = "table-responsive";
    scroll.tabIndex = 0;
    scroll.setAttribute("aria-label", label);
    const table = shippingElement(scroll, "table");
    table.className = "table table-vcenter card-table text-nowrap";
    const heading = shippingElement(table.createTHead(), "tr");
    for (const column of columns) shippingElement(heading, "th", column).scope = "col";
    return table.createTBody();
  }

  function renderOrderCell(cell, orderId, source) {
    if (!orderId) {
      cell.textContent = source?.orderId.slice(0, 64) || "—";
      return;
    }
    const button = shippingButton(cell, orderId, () => {
      if (!dispatch) openOrder(orderId, button);
    });
    button.className = "btn btn-link p-0";
    button.setAttribute("aria-haspopup", "dialog");
  }

  function renderReconciliation(data, byLine) {
    message.textContent = Object.entries(shippingCsvReconcileLabels)
      .filter(([status]) => status === "MATCHED" || status === "MISMATCHED" || data.counts[status] > 0)
      .map(([status, label]) => `${label} ${data.counts[status]}건`).join(" · ");
    const body = resultTable("출고 결과 대조 표", ["행", "주문 번호", "배송 상태", "대조 결과"]);
    for (const result of data.rows) {
      const row = body.insertRow();
      row.insertCell().textContent = String(result.rowNumber);
      renderOrderCell(row.insertCell(), result.orderId, byLine.get(result.rowNumber));
      row.insertCell().textContent = shippingLabels[result.shippingStatus] ?? "—";
      row.insertCell().textContent = shippingCsvReconcileLabels[result.status] ?? "확인 필요";
    }
  }

  function renderCheck(data, byLine) {
    message.textContent = `검사 통과 ${data.passedCount}건 · 확인 필요 ${data.reviewCount}건`;
    const body = resultTable("송장 사전검사 결과", ["선택", "행", "주문 번호", "택배사", "송장 번호", "검사 결과", "출고 결과"]);
    for (const result of data.rows) {
      const row = body.insertRow();
      const source = byLine.get(result.rowNumber);
      const selectionCell = row.insertCell();
      row.insertCell().textContent = String(result.rowNumber);
      renderOrderCell(row.insertCell(), result.orderId, source);
      const canRegister = result.status === "PASSED" && source?.orderId === result.orderId
        && Number.isSafeInteger(result.revision) && result.revision >= 0;
      row.insertCell().textContent = canRegister ? source.carrierCode : "—";
      row.insertCell().textContent = canRegister ? source.trackingNumber : "—";
      row.insertCell().textContent = shippingCsvLabels[result.status] ?? "확인 필요";
      const outcome = row.insertCell();
      if (!canRegister) {
        outcome.textContent = "—";
        continue;
      }
      const selection = shippingElement(selectionCell, "input");
      selection.type = "checkbox";
      selection.className = "form-check-input";
      selection.setAttribute("aria-label", `${result.orderId} 출고 선택`);
      selection.addEventListener("change", updateControls);
      const feedback = shippingElement(outcome, "span", shippingCsvDispatchLabels.READY);
      const registration = { ...source, revision: result.revision, selection, feedback, status: "READY" };
      registration.retry = shippingButton(outcome, "같은 요청 재시도", () => registerRows([registration]));
      registration.retry.className = "btn btn-link btn-sm ms-2";
      registration.retry.hidden = true;
      eligible.push(registration);
    }
    dispatchForm.hidden = !eligible.length;
    updateControls();
  }

  dispatchForm.addEventListener("submit", event => {
    event.preventDefault();
    if (dispatch) return;
    const selected = eligible.filter(row => row.status === "READY" && row.selection.checked);
    const dispatchReason = reason.value.trim();
    if (!selected.length) return;
    dispatchMessage.hidden = false;
    if (!dispatchReason) {
      dispatchMessage.textContent = "출고 사유를 입력해 주세요.";
      reason.focus();
      return;
    }
    if (!window.confirm(`선택한 ${selected.length}건의 택배사와 송장 번호를 확인했나요? 출고를 등록합니다.`)) return;
    for (const row of selected) {
      row.payload = JSON.stringify({
        action: "SHIP", requestKey: crypto.randomUUID(), revision: row.revision,
        carrierCode: row.carrierCode, trackingNumber: row.trackingNumber, reason: dispatchReason,
      });
    }
    void registerRows(selected);
  });

  input.addEventListener("change", clear);
  form.addEventListener("submit", async event => {
    event.preventDefault();
    if (dispatch) return;
    const reconcile = event.submitter?.value === "reconcile";
    const failure = reconcile ? "출고 결과 대조를 완료하지 못했습니다." : "사전검사를 완료하지 못했습니다.";
    clear();
    const file = input.files[0];
    if (!file || file.size > 64 * 1024) {
      message.textContent = "64 KiB 이하의 CSV 파일을 선택해 주세요.";
      return;
    }

    const request = new AbortController();
    pending = request;
    updateControls();
    message.textContent = reconcile ? "저장된 출고 결과와 대조하고 있습니다." : "송장 정보를 검사하고 있습니다.";
    try {
      const bytes = await file.arrayBuffer();
      if (request.signal.aborted) return;
      let text;
      try {
        text = new TextDecoder("utf-8", {fatal: true}).decode(bytes);
      } catch {
        message.textContent = "파일이 UTF-8 CSV인지 확인해 주세요.";
        return;
      }
      let rows;
      try {
        rows = parseShippingCsv(text);
      } catch (error) {
        message.textContent = error.message;
        return;
      }
      const endpoint = reconcile ? "csv-reconcile" : "csv-check";
      const response = await requestAuth(`/api/admin/shipping/orders/${endpoint}`, {
        method: "POST", body: JSON.stringify({rows}), signal: request.signal,
      });
      const body = await readJson(response);
      if (request.signal.aborted) return;
      if (response.status === 401 || response.status === 403) {
        showAccessError(response.status);
        message.textContent = "관리자 권한 또는 세션을 확인해 주세요.";
      } else if (response.ok && Array.isArray(body.data?.rows) && (!reconcile || body.data.counts)) {
        const byLine = new Map(rows.map(row => [row.rowNumber, row]));
        if (reconcile) renderReconciliation(body.data, byLine);
        else renderCheck(body.data, byLine);
      } else {
        message.textContent = `${failure} 파일 내용을 확인한 뒤 다시 시도해 주세요.`;
      }
    } catch {
      if (!request.signal.aborted) message.textContent = `${failure} 다시 시도해 주세요.`;
    } finally {
      if (pending === request) {
        pending = undefined;
        updateControls();
      }
    }
  });
  return clear;
}
