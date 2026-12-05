const inventoryCsvStatuses = {
  MATCHED: "일치",
  MISMATCHED: "차이",
  PRODUCT_NOT_FOUND: "상품 없음",
  DUPLICATE_PRODUCT: "중복",
  INVALID_FIELDS: "입력 오류",
};

const inventoryCsvReasons = {
  INVALID_PRODUCT_ID: "상품 ID 확인",
  INVALID_STOCK_QUANTITY: "판매 가능 수량 확인",
};

const inventoryCsvSaveLabels = {
  SUCCESS: "저장 완료",
  CONFLICT: "재고 변경 충돌",
  FAILED: "저장 실패",
  UNKNOWN: "결과 미확인",
  UNSENT: "미전송",
};

async function saveInventoryCsvRow(row, signal) {
  try {
    const response = await requestAuth(`/api/products/${encodeURIComponent(row.productId)}/inventory`, {
      method: "PUT", signal, body: JSON.stringify({
        stockQuantity: Number(row.stockQuantity), saleStatus: row.saleStatus, expectedVersion: row.stockVersion,
      }),
    });
    if (response.status === 401 || response.status === 403) return "DENIED";
    if (response.status === 409) return "CONFLICT";
    if (response.status === 400 || response.status === 404) return "FAILED";
    if (response.ok) {
      const {data} = await readJson(response);
      if (data?.stockQuantity === Number(row.stockQuantity)) return "SUCCESS";
    }
  } catch (error) {
    if (error.code === "CSRF_INVALID" || error.code === "CSRF_UNAVAILABLE") return "TOKEN_REJECTED";
  }
  return "UNKNOWN";
}

function parseInventoryCsv(text) {
  if (!text.trim()) throw new Error("파일에 대조할 재고 행을 입력해 주세요.");
  const rows = parseCsvRows(text, ["productId", "stockQuantity"],
    "파일에 대조할 재고 행을 입력해 주세요.", "한 번에 최대 100행까지 대조할 수 있습니다.");
  const oversized = rows.find(row => row.productId.length > 64 || row.stockQuantity.length > 64);
  if (oversized) throw new Error(`${oversized.rowNumber}행의 열 값은 각각 최대 64자까지 입력할 수 있습니다.`);
  return rows;
}

function initInventoryCsv(section, handleDenial, refreshInventory) {
  const form = section.querySelector("form");
  const input = form.querySelector("input");
  const button = form.querySelector("button");
  const message = section.querySelector("[data-inventory-csv-message]");
  const output = section.querySelector(".inventory-csv-results");
  const results = output.querySelector("tbody");
  const adjust = section.querySelector("[data-inventory-csv-adjust]");
  const saveMessage = section.querySelector("[data-inventory-csv-save-message]");
  const dialog = section.querySelector("dialog");
  const confirmation = dialog.querySelector("ul");
  let eligible = [];
  let selected = [];
  let pending;
  let saving;
  let attempted = false;

  function updateControls() {
    input.disabled = Boolean(saving);
    button.disabled = Boolean(saving || pending);
    adjust.hidden = eligible.length === 0;
    adjust.disabled = attempted || !eligible.some(entry => entry.selection.checked);
    for (const entry of eligible) entry.selection.disabled = attempted;
  }

  function clear() {
    const interrupted = Boolean(saving);
    pending?.abort();
    saving?.abort();
    pending = undefined;
    saving = undefined;
    attempted = false;
    eligible = [];
    selected = [];
    if (dialog.open) dialog.close();
    confirmation.replaceChildren();
    results.replaceChildren();
    output.hidden = true;
    message.textContent = "";
    saveMessage.textContent = "";
    saveMessage.hidden = true;
    updateControls();
    return interrupted;
  }

  function render(data) {
    for (const row of data.rows) {
      const reason = inventoryCsvReasons[row.reason];
      const status = inventoryCsvStatuses[row.status] ?? "확인 필요";
      const difference = row.difference > 0 ? `+${row.difference}` : row.difference;
      const values = [row.rowNumber, row.productId, row.stockQuantity, row.currentStockQuantity, difference,
        reason ? `${status} · ${reason}` : status];
      const result = results.insertRow();
      for (const value of values) result.insertCell().textContent = value ?? "—";
      const pick = result.insertCell();
      const outcome = result.insertCell();
      outcome.textContent = "—";
      if (row.status !== "MISMATCHED" || typeof row.stockVersion !== "string"
        || !/^\d+$/.test(row.stockVersion) || !["ON_SALE", "STOPPED"].includes(row.saleStatus)) continue;
      const selection = document.createElement("input");
      selection.type = "checkbox";
      selection.setAttribute("aria-label", `상품 ID ${row.productId} 조정 선택`);
      selection.addEventListener("change", updateControls);
      pick.append(selection);
      eligible.push({row, selection, outcome});
    }
    const counts = Object.entries(inventoryCsvStatuses)
      .map(([status, label]) => `${label} ${data.counts[status]}건`).join(" · ");
    message.textContent = `${counts}. 시스템 수량은 조회 시점 기준입니다.`;
    output.hidden = false;
  }

  async function saveRows(entries) {
    const request = new AbortController();
    saving = request;
    attempted = true;
    updateControls();
    saveMessage.hidden = false;
    saveMessage.textContent = `선택한 ${entries.length}건을 저장하고 있습니다.`;
    saveMessage.focus();
    const counts = {SUCCESS: 0, CONFLICT: 0, FAILED: 0, UNKNOWN: 0, UNSENT: entries.length};
    let tokenRejected = false;
    for (const entry of entries) entry.outcome.textContent = inventoryCsvSaveLabels.UNSENT;
    for (const entry of entries) {
      entry.outcome.textContent = "저장 중";
      const result = await saveInventoryCsvRow(entry.row, request.signal);
      if (request.signal.aborted) return;
      if (result === "DENIED") {
        handleDenial({status: 403});
        return;
      }
      tokenRejected = result === "TOKEN_REJECTED";
      const outcome = tokenRejected ? "FAILED" : result;
      entry.outcome.textContent = inventoryCsvSaveLabels[outcome];
      counts[outcome]++;
      counts.UNSENT--;
      if (outcome === "UNKNOWN" || tokenRejected) break;
    }
    const summary = Object.entries(inventoryCsvSaveLabels).map(([status, label]) => `${label} ${counts[status]}건`).join(" · ");
    const guidance = counts.UNKNOWN ? " 조정 이력과 최신 재고로 반영 여부를 확인해 주세요."
      : tokenRejected ? " 보안 토큰 확인에 실패했습니다. 다시 대조해 주세요."
      : counts.CONFLICT || counts.FAILED ? " 최신 재고와 다시 대조해 주세요." : "";
    saveMessage.textContent = `${summary}.${guidance}`;
    saving = undefined;
    updateControls();
    if (counts.SUCCESS || counts.UNKNOWN) void refreshInventory();
  }

  adjust.addEventListener("click", () => {
    if (attempted) return;
    selected = eligible.filter(entry => entry.selection.checked);
    if (!selected.length) return;
    confirmation.replaceChildren(...selected.map(({row}) => {
      const item = document.createElement("li");
      item.textContent = `상품 ID ${row.productId} · ${row.currentStockQuantity}개 → ${row.stockQuantity}개`;
      return item;
    }));
    dialog.showModal();
  });

  dialog.addEventListener("submit", event => {
    if (event.submitter?.value !== "confirm") return;
    event.preventDefault();
    if (attempted || !dialog.open || !selected.length) return;
    dialog.close();
    void saveRows(selected);
  });

  input.addEventListener("change", () => { if (!saving) clear(); });
  form.addEventListener("submit", async event => {
    event.preventDefault();
    if (saving) return;
    clear();
    const file = input.files[0];
    if (!file || file.size > 64 * 1024) {
      message.textContent = "64 KiB 이하의 CSV 파일을 선택해 주세요.";
      return;
    }
    const request = new AbortController();
    pending = request;
    updateControls();
    message.textContent = "현재 판매 가능 수량과 대조하고 있습니다.";
    try {
      const bytes = await file.arrayBuffer();
      if (request.signal.aborted) return;
      let text;
      try {
        text = new TextDecoder("utf-8", {fatal: true}).decode(bytes);
      } catch {
        message.textContent = "파일을 UTF-8 CSV 형식으로 저장한 뒤 다시 선택해 주세요.";
        return;
      }
      let rows;
      try {
        rows = parseInventoryCsv(text);
      } catch (error) {
        message.textContent = error.message;
        return;
      }
      const response = await requestAuth("/api/products/inventory/csv-reconcile", {
        method: "POST", body: JSON.stringify({rows}), signal: request.signal,
      });
      const body = await readJson(response);
      if (request.signal.aborted || handleDenial(response)) return;
      if (!response.ok || !Array.isArray(body.data?.rows) || !body.data.counts) {
        message.textContent = response.status === 400 ? "CSV 입력값을 확인하고 다시 시도해 주세요."
          : "현재 수량을 대조하지 못했습니다. 다시 시도해 주세요.";
        return;
      }
      render(body.data);
    } catch (error) {
      if (request.signal.aborted) return;
      message.textContent = error.code === "CSRF_INVALID" ? "보안 토큰을 다시 받으려면 대조를 다시 실행해 주세요."
        : "현재 수량을 대조하지 못했습니다. 다시 시도해 주세요.";
    } finally {
      if (pending === request) {
        pending = undefined;
        updateControls();
      }
    }
  });
  return clear;
}
