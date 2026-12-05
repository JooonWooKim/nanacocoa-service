const shippingCsvColumns = ["orderId", "carrierCode", "trackingNumber"];
const shippingCsvLabels = {
  PASSED: "검사 통과", INVALID_FIELDS: "필수값 또는 주문 번호 확인", DUPLICATE_ORDER: "파일 내 중복 주문",
  UNKNOWN_CARRIER: "미등록 택배사", INVALID_TRACKING: "송장 번호 형식 오류", ORDER_NOT_FOUND: "주문 없음",
  ON_HOLD: "출고 보류", ALREADY_SHIPPED: "이미 출고됨", NOT_READY: "출고 준비 상태 아님",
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

function initShippingCsv(openOrder, showAccessError) {
  const form = document.getElementById("shipping-csv-form");
  const input = document.getElementById("shipping-csv-file");
  const message = document.getElementById("shipping-csv-message");
  const output = document.getElementById("shipping-csv-results");
  const submit = form.querySelector("button[type=submit]");
  let pending;

  function clear() {
    pending?.abort();
    pending = undefined;
    output.replaceChildren();
    message.textContent = "";
    submit.disabled = false;
  }

  function render(data, inputRows) {
    const numbers = new Map(inputRows.map(row => [row.rowNumber, row.orderId]));
    message.textContent = `검사 통과 ${data.passedCount}건 · 확인 필요 ${data.reviewCount}건`;
    const scroll = shippingElement(output, "div");
    scroll.className = "table-responsive";
    scroll.tabIndex = 0;
    scroll.setAttribute("aria-label", "송장 사전검사 결과");
    const table = shippingElement(scroll, "table");
    table.className = "table table-vcenter card-table text-nowrap";
    const heading = shippingElement(table.createTHead(), "tr");
    for (const label of ["행", "주문 번호", "검사 결과"]) shippingElement(heading, "th", label).scope = "col";
    const body = table.createTBody();
    for (const result of data.rows) {
      const row = body.insertRow();
      row.insertCell().textContent = String(result.rowNumber);
      const order = row.insertCell();
      if (result.orderId) {
        const button = shippingButton(order, result.orderId, () => openOrder(result.orderId, button));
        button.className = "btn btn-link p-0";
        button.setAttribute("aria-haspopup", "dialog");
      } else {
        order.textContent = numbers.get(result.rowNumber)?.slice(0, 64) || "—";
      }
      row.insertCell().textContent = shippingCsvLabels[result.status] ?? "확인 필요";
    }
  }

  input.addEventListener("change", clear);
  form.addEventListener("submit", async event => {
    event.preventDefault();
    clear();
    const file = input.files[0];
    if (!file || file.size > 64 * 1024) {
      message.textContent = "64 KiB 이하의 CSV 파일을 선택해 주세요.";
      return;
    }

    const request = new AbortController();
    pending = request;
    submit.disabled = true;
    message.textContent = "송장 정보를 검사하고 있습니다.";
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
      const response = await requestAuth("/api/admin/shipping/orders/csv-check", {
        method: "POST", body: JSON.stringify({rows}), signal: request.signal,
      });
      const body = await readJson(response);
      if (request.signal.aborted) return;
      if (response.status === 401 || response.status === 403) {
        showAccessError(response.status);
        message.textContent = "관리자 권한 또는 세션을 확인해 주세요.";
      } else if (response.ok && Array.isArray(body.data?.rows)) {
        render(body.data, rows);
      } else {
        message.textContent = "사전검사를 완료하지 못했습니다. 파일 내용을 확인한 뒤 다시 시도해 주세요.";
      }
    } catch {
      if (!request.signal.aborted) message.textContent = "사전검사를 완료하지 못했습니다. 다시 시도해 주세요.";
    } finally {
      if (pending === request) {
        pending = undefined;
        submit.disabled = false;
      }
    }
  });
  return clear;
}
