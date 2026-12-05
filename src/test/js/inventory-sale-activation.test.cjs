const assert = require("node:assert/strict");
const fs = require("node:fs");
const test = require("node:test");
const vm = require("node:vm");

function loadActivation() {
  const context = vm.createContext({});
  for (const script of ["inventory-change.js", "inventory-sale-activation.js"]) {
    vm.runInContext(fs.readFileSync(`src/main/resources/static/${script}`, "utf8"), context);
  }
  context.readJson = async response => response;
  return context;
}

test("activates by exact product ID and version and requires a confirmed sale status", async () => {
  const context = loadActivation();
  const row = {productId: "9223372036854775807", stockQuantity: "3", stockVersion: "9007199254740993"};
  const signal = new AbortController().signal;
  context.requestAuth = async (url, request) => {
    assert.equal(url, "/api/products/9223372036854775807/inventory/activate");
    assert.equal(request.method, "POST");
    assert.equal(request.signal, signal);
    assert.deepEqual(JSON.parse(request.body), {expectedVersion: "9007199254740993"});
    return {ok: true, data: {availability: "ON_SALE"}};
  };
  assert.equal(await context.activateInventoryRow(row, signal), "SUCCESS");
  context.requestAuth = async () => ({ok: true, data: {availability: "STOPPED"}});
  assert.equal(await context.activateInventoryRow(row, signal), "UNKNOWN");
});

test("aborting a pending change stops later requests even if the current response arrives", async () => {
  const context = loadActivation();
  const request = new AbortController();
  const calls = [];
  const entries = [{row: {productId: "1"}, outcome: {}}, {row: {productId: "2"}, outcome: {}}];
  const result = await context.applyInventoryChanges(entries, request.signal, async row => {
    calls.push(row.productId);
    request.abort();
    return "SUCCESS";
  });
  assert.equal(result, null);
  assert.deepEqual(calls, ["1"]);
});
