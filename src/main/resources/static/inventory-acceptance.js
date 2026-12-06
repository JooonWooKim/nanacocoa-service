const acceptanceStatuses = {
  MATCHED: "일치",
  STOCK_MISMATCH: "수량 차이",
  AVAILABILITY_MISMATCH: "상태 차이",
  STOCK_AND_AVAILABILITY_MISMATCH: "수량·상태 차이",
  PRODUCT_NOT_FOUND: "상품 없음",
  DUPLICATE_PRODUCT: "중복",
  INVALID_FIELDS: "입력 오류",
};

const acceptanceAvailabilityLabels = {ON_SALE: "판매 중", SOLD_OUT: "품절", STOPPED: "판매 중지"};
const acceptanceReasons = {
  INVALID_PRODUCT_ID: "상품 ID 확인",
  INVALID_STOCK_QUANTITY: "기대 수량 확인",
  INVALID_EXPECTED_AVAILABILITY: "기대 상태 확인",
  INCONSISTENT_EXPECTATION: "기대 수량과 상태 조합 확인",
};

function parseInventoryAcceptanceCsv(text) {
  return parseInventoryCsv(text, ["productId", "stockQuantity", "expectedAvailability"]);
}

function initInventoryAcceptance(section, handleDenial) {
  const form = section.querySelector("form");
  const input = form.querySelector("input");
  const submit = form.querySelector("button");
  const feedback = section.querySelector("[data-acceptance-message]");
  const output = section.querySelector("[data-acceptance-output]");
  const table = output.querySelector("tbody");
  const checkedAt = output.querySelector("time");
  const download = output.querySelector("[data-acceptance-download]");
  let pending;
  let report;

  function clear() {
    pending?.abort();
    pending = undefined;
    report = undefined;
    checkedAt.dateTime = checkedAt.textContent = "";
    table.replaceChildren();
    output.hidden = true;
    download.disabled = true;
    submit.disabled = false;
    feedback.textContent = "";
  }

  function render(data) {
    for (const row of data.rows) {
      const reason = acceptanceReasons[row.reason];
      const status = acceptanceStatuses[row.status] ?? "확인 필요";
      const values = [row.rowNumber, row.productId, row.stockQuantity, row.currentStockQuantity,
        acceptanceAvailabilityLabels[row.expectedAvailability], acceptanceAvailabilityLabels[row.currentAvailability],
        reason ? `${status} · ${reason}` : status];
      const item = table.insertRow();
      for (const value of values) item.insertCell().textContent = value ?? "—";
    }
    checkedAt.dateTime = checkedAt.textContent = data.checkedAt;
    feedback.textContent = Object.entries(acceptanceStatuses)
      .map(([status, label]) => `${label} ${data.counts[status]}건`).join(" · ");
    report = {checkedAt: data.checkedAt, rows: data.rows, counts: data.counts};
    output.hidden = false;
    download.disabled = false;
  }

  download.addEventListener("click", () => {
    if (!report) return;
    const blob = new Blob([JSON.stringify(report, null, 2) + "\n"], {type: "application/json"});
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = "inventory-acceptance-reconciliation.json";
    document.body.append(link);
    try {
      link.click();
    } finally {
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 0);
    }
  });

  input.addEventListener("change", clear);
  form.addEventListener("submit", async event => {
    event.preventDefault();
    clear();
    const file = input.files[0];
    if (!file || file.size > 64 * 1024) {
      feedback.textContent = "64 KiB 이하의 CSV 파일을 선택해 주세요.";
      return;
    }
    const request = new AbortController();
    pending = request;
    submit.disabled = true;
    feedback.textContent = "현재 수량과 공개 판매 상태를 대조하고 있습니다.";
    try {
      const bytes = await file.arrayBuffer();
      if (request.signal.aborted) return;
      let text;
      try {
        text = new TextDecoder("utf-8", {fatal: true}).decode(bytes);
      } catch {
        feedback.textContent = "파일을 UTF-8 CSV 형식으로 저장한 뒤 다시 선택해 주세요.";
        return;
      }
      let rows;
      try {
        rows = parseInventoryAcceptanceCsv(text);
      } catch (error) {
        feedback.textContent = error.message;
        return;
      }
      const response = await requestAuth("/api/products/inventory/acceptance-reconcile", {
        method: "POST", body: JSON.stringify({rows}), signal: request.signal,
      });
      if (request.signal.aborted || handleDenial(response)) return;
      const {data} = await readJson(response);
      if (request.signal.aborted) return;
      if (!response.ok || !Array.isArray(data?.rows) || !data.counts || typeof data.checkedAt !== "string") {
        feedback.textContent = response.status === 400 ? "CSV 입력값을 확인하고 다시 시도해 주세요."
          : "인수 대조를 완료하지 못했습니다. 다시 시도해 주세요.";
        return;
      }
      render(data);
    } catch (error) {
      if (request.signal.aborted) return;
      feedback.textContent = ["CSRF_INVALID", "CSRF_UNAVAILABLE"].includes(error.code)
        ? "보안 토큰을 확인하지 못했습니다. 다시 대조해 주세요."
        : "인수 대조를 완료하지 못했습니다. 다시 시도해 주세요.";
    } finally {
      if (pending === request) {
        pending = undefined;
        submit.disabled = false;
      }
    }
  });
  return clear;
}
