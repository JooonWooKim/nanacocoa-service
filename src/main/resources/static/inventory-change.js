const inventoryChangeLabels = {
  SUCCESS: "저장 완료",
  CONFLICT: "재고 변경 충돌",
  FAILED: "저장 실패",
  UNKNOWN: "결과 미확인",
  UNSENT: "미전송",
};

async function requestInventoryChange(url, options, confirmsSave) {
  try {
    const response = await requestAuth(url, options);
    if (response.status === 401 || response.status === 403) return "DENIED";
    if (response.status === 409) return "CONFLICT";
    if (response.status === 400 || response.status === 404) return "FAILED";
    if (response.ok && confirmsSave((await readJson(response)).data)) return "SUCCESS";
  } catch (error) {
    if (error.code === "CSRF_INVALID" || error.code === "CSRF_UNAVAILABLE") return "TOKEN_REJECTED";
  }
  return "UNKNOWN";
}

async function applyInventoryChanges(entries, signal, writeRow) {
  const counts = {SUCCESS: 0, CONFLICT: 0, FAILED: 0, UNKNOWN: 0, UNSENT: entries.length};
  let tokenRejected = false;
  for (const entry of entries) entry.outcome.textContent = inventoryChangeLabels.UNSENT;
  for (const entry of entries) {
    if (signal.aborted) return null;
    entry.outcome.textContent = "저장 중";
    const result = await writeRow(entry.row, signal);
    if (signal.aborted) return null;
    if (result === "DENIED") return {denied: true};
    tokenRejected = result === "TOKEN_REJECTED";
    const outcome = tokenRejected ? "FAILED" : result;
    entry.outcome.textContent = inventoryChangeLabels[outcome];
    counts[outcome]++;
    counts.UNSENT--;
    if (outcome === "UNKNOWN" || tokenRejected) break;
  }
  return {counts, tokenRejected};
}

function inventoryChangeSummary(counts) {
  return Object.entries(inventoryChangeLabels).map(([status, label]) => `${label} ${counts[status]}건`).join(" · ");
}
