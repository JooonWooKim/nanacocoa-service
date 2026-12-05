const assert = require("node:assert/strict");
const fs = require("node:fs");
const test = require("node:test");
const vm = require("node:vm");

function loadInventoryCsv() {
  const context = vm.createContext({AbortController, TextDecoder});
  for (const script of ["csv.js", "inventory-csv.js"]) {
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
      return {insertCell() { const cell = {}; cells.push(cell); return cell; }};
    },
  };
  const message = {};
  const output = {hidden: true, querySelector: () => body};
  const nodes = {form, "[data-inventory-csv-message]": message, ".inventory-csv-results": output};
  context.initInventoryCsv({querySelector: key => nodes[key]}, () => false);
  return {
    select(bytes) {
      input.files = [new Blob([bytes])];
      events.change();
    },
    submit: () => events.submit({preventDefault() {}}), button, message, output, resultRows,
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
  assert.deepEqual(ui.resultRows[0].map(cell => cell.textContent), [2, "2", "0", "0", "0", "일치"]);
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
