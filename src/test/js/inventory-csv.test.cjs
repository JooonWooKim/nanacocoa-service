const assert = require("node:assert/strict");
const fs = require("node:fs");
const test = require("node:test");
const vm = require("node:vm");

function loadInventoryCsv() {
  const context = vm.createContext({AbortController, TextDecoder});
  for (const script of ["csv.js", "inventory-change.js", "inventory-csv.js"]) {
    vm.runInContext(fs.readFileSync(`src/main/resources/static/${script}`, "utf8"), context);
  }
  return context;
}

const header = "productId,stockQuantity\n";

test("keeps physical lines and numeric strings with reordered columns, BOM, CRLF and quotes", () => {
  const {parseInventoryCsv} = loadInventoryCsv();
  const rows = parseInventoryCsv('\uFEFF"stockQuantity",productId\r\n" 0 ",9223372036854775807\r\n\r\n3,"00042"\r\n4');
  assert.deepEqual(JSON.parse(JSON.stringify(rows)), [
    {rowNumber: 2, stockQuantity: "0", productId: "9223372036854775807"},
    {rowNumber: 4, stockQuantity: "3", productId: "00042"},
    {rowNumber: 5, stockQuantity: "4", productId: ""},
  ]);
});

test("rejects empty data, malformed CSV and exceeded row or field limits", () => {
  const {parseInventoryCsv} = loadInventoryCsv();
  assert.throws(() => parseInventoryCsv(""), /대조할 재고 행/);
  assert.throws(() => parseInventoryCsv(header), /대조할 재고 행/);
  assert.throws(() => parseInventoryCsv("productId,productId\n1,2"), /첫 행/);
  assert.throws(() => parseInventoryCsv(header + '1,"2\n3"'), /2행.*따옴표/);
  assert.throws(() => parseInventoryCsv(header + "1,2,3"), /2행.*열 개수/);
  assert.throws(() => parseInventoryCsv(header + "1,2\n".repeat(101)), /100행/);
  assert.throws(() => parseInventoryCsv(header + "1," + "0".repeat(65)), /2행.*64자/);
  assert.equal(parseInventoryCsv(header + "1,2\n".repeat(100)).length, 100);
});

function csvForm(context) {
  const events = {};
  const input = {files: [], addEventListener: (event, listener) => { events[event] = listener; }};
  const button = {};
  const form = {querySelector: selector => selector === "input" ? input : button, addEventListener: input.addEventListener};
  const resultRows = [];
  const body = {
    replaceChildren: () => { resultRows.length = 0; },
    insertRow() {
      const cells = [];
      resultRows.push(cells);
      return {insertCell() { const cell = {append(child) { this.child = child; }}; cells.push(cell); return cell; }};
    },
  };
  const message = {};
  const output = {hidden: true, querySelector: () => body};
  function element() {
    const listeners = {};
    return {addEventListener(type, listener) { listeners[type] = listener; }, fire(type, event) { listeners[type]?.(event); },
      setAttribute() {}, focus() {}, replaceChildren(...nodes) { this.children = nodes; }};
  }
  context.document = {createElement: element};
  const confirmation = element();
  const dialog = Object.assign(element(), {querySelector: () => confirmation, showModal() { this.open = true; }, close() { this.open = false; }});
  const adjust = element();
  const saveMessage = element();
  let refreshed;
  const refresh = new Promise(resolve => { refreshed = resolve; });
  const nodes = {form, "[data-inventory-csv-message]": message, ".inventory-csv-results": output,
    "[data-inventory-csv-adjust]": adjust, "[data-inventory-csv-save-message]": saveMessage, dialog};
  const clear = context.initInventoryCsv({querySelector: key => nodes[key]}, response => {
    if (![401, 403].includes(response.status)) return false;
    clear();
    return true;
  }, refreshed);
  return {
    select(bytes) {
      input.files = [new Blob([bytes])];
      events.change();
    },
    submit: () => events.submit({preventDefault() {}}), input, button, message, output, resultRows,
    adjust, dialog, confirmation, saveMessage, refresh,
  };
}

test("clears previous results, ignores a late request and restores the form after a failure", async () => {
  const context = loadInventoryCsv();
  const ui = csvForm(context);
  let finishPrevious, startedPrevious;
  const previousStarted = new Promise(resolve => { startedPrevious = resolve; });
  const previousResponse = new Promise(resolve => { finishPrevious = resolve; });
  const requests = [];
  function success(productId) {
    return {ok: true, data: {
      counts: {MATCHED: 1, MISMATCHED: 0, PRODUCT_NOT_FOUND: 0, DUPLICATE_PRODUCT: 0, INVALID_FIELDS: 0},
      rows: [{rowNumber: 2, productId, stockQuantity: "0", currentStockQuantity: "0", difference: "0", status: "MATCHED"}],
    }};
  }
  context.readJson = async response => response;
  context.requestAuth = async (_url, request) => {
    requests.push(request);
    if (requests.length === 1) {
      startedPrevious();
      return previousResponse;
    }
    if (requests.length === 2) return success("2");
    return {ok: false, status: 500};
  };

  ui.select(header + "1,0");
  const first = ui.submit();
  await previousStarted;
  ui.select(header + "2,0");
  assert.equal(requests[0].signal.aborted, true);
  assert.equal(ui.output.hidden, true);
  await ui.submit();
  finishPrevious(success("1"));
  await first;
  assert.deepEqual(ui.resultRows[0].slice(0, 6).map(cell => cell.textContent), [2, "2", "0", "0", "0", "일치"]);
  assert.match(ui.message.textContent, /일치 1건.*조회 시점/);
  assert.equal(ui.output.hidden, false);

  await ui.submit();
  assert.equal(ui.resultRows.length, 0);
  assert.equal(ui.output.hidden, true);
  assert.equal(ui.button.disabled, false);
  assert.match(ui.message.textContent, /다시 시도/);
});

test("reports invalid UTF-8 and an oversized file without making a request", async () => {
  const context = loadInventoryCsv();
  const ui = csvForm(context);
  let requests = 0;
  context.requestAuth = () => { requests++; };
  ui.select(Uint8Array.of(255));
  await ui.submit();
  assert.match(ui.message.textContent, /UTF-8/);
  ui.select("a".repeat(64 * 1024 + 1));
  await ui.submit();
  assert.match(ui.message.textContent, /64 KiB/);
  assert.equal(requests, 0);
});

test("confirms only chosen rows and stops after an ambiguous write while retaining prior outcomes", async () => {
  const context = loadInventoryCsv();
  const ui = csvForm(context);
  const rows = ["1", "2", "3", "4", "5"].map((productId, index) => ({rowNumber: index + 2, productId,
    stockQuantity: "2", currentStockQuantity: "5", difference: "-3", status: "MISMATCHED",
    stockVersion: "9007199254740993", saleStatus: "STOPPED"}));
  rows.push({rowNumber: 7, productId: "6", stockQuantity: "2", status: "MATCHED"});
  const sent = [];
  context.readJson = async response => response;
  context.requestAuth = async (url, request) => {
    if (request.method === "POST") return {ok: true, data: {rows, counts: {MISMATCHED: 5, MATCHED: 1}}};
    sent.push({url, body: JSON.parse(request.body)});
    assert.equal(ui.input.disabled, true);
    if (sent.length === 1) return {ok: true, data: {stockQuantity: 2}};
    if (sent.length === 2) return {ok: false, status: 409};
    throw new Error("response lost");
  };
  ui.select(header + "1,2");
  await ui.submit();
  assert.equal(ui.adjust.disabled, true);
  assert.equal(ui.resultRows[5][6].child, undefined);
  for (const index of [0, 2, 3, 4]) {
    const checkbox = ui.resultRows[index][6].child;
    checkbox.checked = true;
    checkbox.fire("change");
  }
  ui.adjust.fire("click");
  assert.equal(ui.confirmation.children.length, 4);
  assert.match(ui.confirmation.children[0].textContent, /5개 → 2개/);
  ui.dialog.close();
  assert.equal(sent.length, 0);
  ui.adjust.fire("click");
  ui.dialog.fire("submit", {submitter: {value: "confirm"}, preventDefault() {}});
  await ui.refresh;
  assert.deepEqual(sent.map(request => request.url), [1, 3, 4].map(id => `/api/products/${id}/inventory`));
  assert.deepEqual(sent[0].body, {stockQuantity: 2, saleStatus: "STOPPED", expectedVersion: "9007199254740993"});
  assert.deepEqual(ui.resultRows.map(row => row[7].textContent), ["저장 완료", "—", "재고 변경 충돌", "결과 미확인", "미전송", "—"]);
  assert.match(ui.saveMessage.textContent, /조정 이력.*반영 여부/);
  assert.equal(ui.input.disabled, false);
  assert.equal(ui.adjust.disabled, true);
});

test("distinguishes known validation failure, session denial and CSRF rejection from an unknown write", async () => {
  const context = loadInventoryCsv();
  const row = {productId: "1", stockQuantity: "2", stockVersion: "1", saleStatus: "ON_SALE"};
  for (const [status, expected] of [[400, "FAILED"], [404, "FAILED"], [401, "DENIED"], [403, "DENIED"], [500, "UNKNOWN"]]) {
    context.requestAuth = async () => ({status});
    assert.equal(await context.saveInventoryCsvRow(row), expected);
  }
  for (const code of ["CSRF_INVALID", "CSRF_UNAVAILABLE"]) {
    context.requestAuth = async () => { throw Object.assign(new Error("CSRF"), {code}); };
    assert.equal(await context.saveInventoryCsvRow(row), "TOKEN_REJECTED");
  }
});
