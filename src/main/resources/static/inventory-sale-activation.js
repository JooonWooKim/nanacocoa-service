function activateInventoryRow(row, signal) {
  return requestInventoryChange(`/api/products/${encodeURIComponent(row.productId)}/inventory/activate`, {
    method: "POST", signal, body: JSON.stringify({expectedVersion: row.stockVersion}),
  }, data => data?.availability === "ON_SALE");
}

function initInventorySaleActivation(section, handleDenial, refreshInventory) {
  const form = section.querySelector("form");
  const query = form.elements.q;
  const search = form.querySelector("button");
  const refresh = section.querySelector("[data-activation-refresh]");
  const lookupMessage = section.querySelector("[data-activation-message]");
  const output = section.querySelector(".inventory-activation-results");
  const table = output.querySelector("tbody");
  const pagination = section.querySelector("nav");
  const previous = pagination.querySelector("[data-activation-previous]");
  const next = pagination.querySelector("[data-activation-next]");
  const apply = section.querySelector("[data-activation-apply]");
  const saveMessage = section.querySelector("[data-activation-save-message]");
  const dialog = section.querySelector("dialog");
  const confirmation = dialog.querySelector("ul");
  let term = "";
  let currentPage = 0;
  let totalPages = 0;
  let entries = [];
  let selected = [];
  let loading;
  let saving;
  let attempted = false;

  function updateControls() {
    query.disabled = search.disabled = refresh.disabled = Boolean(saving);
    previous.disabled = Boolean(loading || saving) || currentPage === 0;
    next.disabled = Boolean(loading || saving) || currentPage + 1 >= totalPages;
    apply.hidden = entries.length === 0;
    apply.disabled = attempted || !entries.some(entry => entry.selection.checked);
    for (const entry of entries) entry.selection.disabled = attempted;
  }

  function clear() {
    const interrupted = Boolean(saving);
    loading?.abort();
    saving?.abort();
    loading = saving = undefined;
    entries = selected = [];
    attempted = false;
    totalPages = 0;
    if (dialog.open) dialog.close();
    confirmation.replaceChildren();
    table.replaceChildren();
    output.hidden = pagination.hidden = saveMessage.hidden = true;
    lookupMessage.textContent = saveMessage.textContent = "";
    updateControls();
    return interrupted;
  }

  function renderPage(data) {
    currentPage = data.page;
    totalPages = data.totalPages;
    for (const row of data.items) {
      const tr = table.insertRow();
      const selection = document.createElement("input");
      selection.type = "checkbox";
      selection.setAttribute("aria-label", `상품 ID ${row.productId} 판매 선택`);
      selection.addEventListener("change", updateControls);
      tr.insertCell().append(selection);
      for (const value of [row.productId, row.name, row.stockQuantity]) tr.insertCell().textContent = value;
      const outcome = tr.insertCell();
      outcome.textContent = "—";
      entries.push({row, selection, outcome});
    }
    lookupMessage.textContent = data.totalElements
      ? `판매 활성화 대상 ${data.totalElements}개 · ${currentPage + 1}/${totalPages} 페이지`
      : "판매 활성화 대상 상품이 없습니다.";
    output.hidden = !entries.length;
    pagination.hidden = totalPages <= 1;
  }

  async function load(index = 0) {
    if (saving) return;
    clear();
    currentPage = index;
    const request = new AbortController();
    loading = request;
    updateControls();
    lookupMessage.textContent = "판매 활성화 대상을 불러오는 중입니다.";
    try {
      const params = new URLSearchParams({q: term, page: String(index)});
      const response = await requestAuth(`/api/products/inventory/activation-candidates?${params}`, {signal: request.signal});
      if (request.signal.aborted || handleDenial(response)) return;
      const {data} = await readJson(response);
      if (request.signal.aborted) return;
      if (!response.ok || !Array.isArray(data?.items) || !Number.isInteger(data.totalPages)) {
        throw new Error("판매 활성화 대상 조회 실패");
      }
      if (index > 0 && index >= data.totalPages) {
        await load(Math.max(0, data.totalPages - 1));
        return;
      }
      renderPage(data);
    } catch {
      if (!request.signal.aborted) lookupMessage.textContent = "대상을 불러오지 못했습니다. 새로고침해 주세요.";
    } finally {
      if (loading === request) {
        loading = undefined;
        updateControls();
      }
    }
  }

  async function activateRows(rows) {
    const request = new AbortController();
    saving = request;
    attempted = true;
    updateControls();
    saveMessage.hidden = false;
    saveMessage.textContent = `선택한 상품 ${rows.length}개의 판매를 활성화하고 있습니다.`;
    saveMessage.focus();
    const result = await applyInventoryChanges(rows, request.signal, activateInventoryRow);
    if (!result || request.signal.aborted) return;
    if (result.denied) {
      handleDenial({status: 403});
      return;
    }
    const {counts, tokenRejected} = result;
    const guidance = counts.UNKNOWN ? " 최신 재고와 조정 이력에서 반영 여부를 확인해 주세요."
      : tokenRejected ? " 보안 토큰을 확인하지 못했습니다. 대상을 다시 조회해 주세요."
      : " 최신 대상은 새로고침해 확인할 수 있습니다.";
    saveMessage.textContent = `${inventoryChangeSummary(counts)}.${guidance}`;
    saving = undefined;
    updateControls();
    if (counts.SUCCESS || counts.UNKNOWN) void refreshInventory();
  }

  form.addEventListener("submit", event => {
    event.preventDefault();
    if (saving) return;
    term = query.value.trim();
    void load();
  });
  refresh.addEventListener("click", () => void load(currentPage));
  previous.addEventListener("click", () => void load(currentPage - 1));
  next.addEventListener("click", () => void load(currentPage + 1));

  apply.addEventListener("click", () => {
    if (attempted || dialog.open) return;
    selected = entries.filter(entry => entry.selection.checked);
    if (!selected.length) return;
    confirmation.replaceChildren(...selected.map(({row}) => {
      const item = document.createElement("li");
      item.textContent = `${row.name} · 상품 ID ${row.productId} · 판매 가능 ${row.stockQuantity}개`;
      return item;
    }));
    dialog.showModal();
  });
  dialog.addEventListener("submit", event => {
    if (event.submitter?.value !== "confirm") return;
    event.preventDefault();
    if (attempted || !dialog.open || !selected.length) return;
    dialog.close();
    void activateRows(selected);
  });
  return {clear, load};
}
