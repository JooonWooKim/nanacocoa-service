const assert = require("node:assert/strict");
const fs = require("node:fs");
const test = require("node:test");
const vm = require("node:vm");

const header = "productId,stockQuantity,expectedAvailability\n";

function loadAcceptance() {
  const context = vm.createContext({AbortController, TextDecoder, Blob, setTimeout});
  for (const script of ["csv.js", "inventory-csv.js", "inventory-acceptance.js"]) {
    vm.runInContext(fs.readFileSync(`src/main/resources/static/${script}`, "utf8"), context);
  }
  return context;
}

test("uses the three acceptance headers and preserves physical lines and numeric strings", () => {
  const {parseInventoryAcceptanceCsv} = loadAcceptance();
  const csv = '\uFEFF"expectedAvailability",productId,stockQuantity\r\nSOLD_OUT,9223372036854775807,0\r\n\r\n"STOPPED","0042","2"';
  assert.deepEqual(JSON.parse(JSON.stringify(parseInventoryAcceptanceCsv(csv))), [
    {rowNumber: 2, productId: "9223372036854775807", stockQuantity: "0", expectedAvailability: "SOLD_OUT"},
    {rowNumber: 4, productId: "0042", stockQuantity: "2", expectedAvailability: "STOPPED"},
  ]);
  assert.throws(() => parseInventoryAcceptanceCsv("productId,stockQuantity\n1,2"), /첫 행/);
  assert.throws(() => parseInventoryAcceptanceCsv(header + "1,0," + "A".repeat(65)), /2행.*64자/);
  assert.throws(() => parseInventoryAcceptanceCsv(header + "1,0,STOPPED\n".repeat(101)), /100행/);
});

function acceptanceForm(context) {
  function element() {
    const events = {};
    return {addEventListener(type, listener) { events[type] = listener; }, emit(type, event) { return events[type](event); }};
  }
  const input = element(), submit = element(), form = element(), download = element();
  const feedback = {}, checkedAt = {}, rows = [];
  const table = {
    replaceChildren() { rows.length = 0; },
    insertRow() {
      const cells = [];
      rows.push(cells);
      return {insertCell() { const cell = {}; cells.push(cell); return cell; }};
    },
  };
  const formNodes = {input, button: submit};
  const outputNodes = {tbody: table, time: checkedAt, "[data-acceptance-download]": download};
  form.querySelector = name => formNodes[name];
  const output = {hidden: true, querySelector: name => outputNodes[name]};
  const elements = {form, "[data-acceptance-message]": feedback, "[data-acceptance-output]": output};
  const files = [];
  const blobs = new Map();
  context.document = {
    body: {append() {}},
    createElement() { return {remove() {}, click() { files.push({name: this.download, blob: blobs.get(this.href)}); }}; },
  };
  context.URL = {
    createObjectURL(blob) { const url = String(blobs.size); blobs.set(url, blob); return url; },
    revokeObjectURL(url) { blobs.delete(url); },
  };
  const clear = context.initInventoryAcceptance({querySelector: name => elements[name]}, response => {
    if (response.status !== 403) return false;
    clear();
    return true;
  });
  return {
    select(body) { input.files = [new Blob([body])]; input.emit("change"); },
    submit: () => form.emit("submit", {preventDefault() {}}),
    download: () => download.emit("click"), rows, output, feedback, checkedAt, files,
  };
}

test("displays and downloads the same fresh result and drops previous or failed reports", async () => {
  const context = loadAcceptance();
  const ui = acceptanceForm(context);
  let release, arrived;
  const oldResult = new Promise(resolve => { release = resolve; });
  const oldStarted = new Promise(resolve => { arrived = resolve; });
  const checkedAt = "2026-12-07T09:00:00.000Z";
  const counts = {MATCHED: 0, STOCK_MISMATCH: 0, AVAILABILITY_MISMATCH: 1, STOCK_AND_AVAILABILITY_MISMATCH: 0,
    PRODUCT_NOT_FOUND: 0, DUPLICATE_PRODUCT: 0, INVALID_FIELDS: 0};
  const row = {rowNumber: 2, productId: "2", stockQuantity: "2", currentStockQuantity: "2",
    expectedAvailability: "ON_SALE", currentAvailability: "STOPPED", status: "AVAILABILITY_MISMATCH"};
  let calls = 0;
  context.readJson = async response => response;
  context.requestAuth = async (_url, options) => {
    calls++;
    if (calls === 1) { arrived(options.signal); return oldResult; }
    if (calls === 2) return {ok: true, data: {checkedAt, rows: [row], counts}};
    return {ok: false, status: 500};
  };

  ui.select(header + "1,2,ON_SALE");
  const old = ui.submit();
  const signal = await oldStarted;
  ui.select(header + "2,2,ON_SALE");
  assert.equal(signal.aborted, true);
  await ui.submit();
  release({ok: true, data: {checkedAt, rows: [{...row, productId: "1"}], counts}});
  await old;
  assert.equal(ui.checkedAt.textContent, checkedAt);
  assert.deepEqual(ui.rows[0].map(cell => cell.textContent), [2, "2", "2", "2", "판매 중", "판매 중지", "상태 차이"]);
  assert.match(ui.feedback.textContent, /상태 차이 1건/);
  ui.download();
  assert.equal(ui.files[0].name, "inventory-acceptance-reconciliation.json");
  assert.deepEqual(JSON.parse(await ui.files[0].blob.text()), {checkedAt, rows: [row], counts});

  await ui.submit();
  ui.download();
  assert.equal(ui.output.hidden, true);
  assert.equal(ui.rows.length, 0);
  assert.equal(ui.files.length, 1);
  assert.match(ui.feedback.textContent, /다시 시도/);
});
