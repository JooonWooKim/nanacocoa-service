const assert = require("node:assert/strict");
const fs = require("node:fs");
const test = require("node:test");
const vm = require("node:vm");

const context = vm.createContext({});
vm.runInContext(fs.readFileSync("src/main/resources/static/csv.js", "utf8"), context);
vm.runInContext(fs.readFileSync("src/main/resources/static/shipping-csv.js", "utf8"), context);

test("reads UTF-8 BOM, reordered quoted headers, CRLF, leading zeroes and physical row numbers", () => {
  const result = context.parseShippingCsv('\uFEFF"trackingNumber",orderId,carrierCode\r\n"0012345678",NC-1,test\r\n\r\n"abc,def",NC-2\r\n');
  assert.deepEqual(JSON.parse(JSON.stringify(result)), [
    {rowNumber: 2, orderId: "NC-1", carrierCode: "test", trackingNumber: "0012345678"},
    {rowNumber: 4, orderId: "NC-2", carrierCode: "", trackingNumber: "abc,def"},
  ]);
});

test("reports malformed headers, quoted fields, extra columns and the row cap", () => {
  const header = "orderId,carrierCode,trackingNumber\n";
  assert.throws(() => context.parseShippingCsv("orderId,trackingNumber,orderId\n"), /첫 행/);
  assert.throws(() => context.parseShippingCsv(header + 'NC-1,"test,0012345678'), /2행/);
  assert.throws(() => context.parseShippingCsv(header + "NC-1,test,0012345678,extra"), /2행/);
  assert.throws(() => context.parseShippingCsv(header + "NC-1,test,0012345678\n".repeat(101)), /100행/);
  assert.throws(() => context.parseShippingCsv(header), /검사할 송장 행/);
});

test("uses the existing write endpoint and preserves the prepared payload for an explicit retry", async () => {
  const signal = new AbortController().signal;
  const sent = [];
  context.requestAuth = async (url, options) => {
    sent.push({url, ...options});
    if (sent.length === 1) throw new Error("response lost");
    return {ok: true};
  };
  context.readJson = async () => ({data:{order:{orderId:"NC-01"}}});
  const row = {orderId:"NC-01", payload:JSON.stringify({requestKey:"fixed", revision:0, trackingNumber:"0012345678"})};
  assert.equal(await context.registerShippingCsvRow(row, signal), "UNKNOWN");
  assert.equal(await context.registerShippingCsvRow(row, signal), "SUCCESS");
  assert.deepEqual(sent, Array(2).fill({url:"/api/admin/shipping/orders/NC-01", method:"POST", body:row.payload, signal}));
});

test("distinguishes conflicts, authorization failures and ambiguous server responses", async () => {
  const row = {orderId:"NC-01", payload:"{}"};
  for (const [status, expected] of [[409,"CONFLICT"], [401,"DENIED"], [403,"DENIED"], [503,"UNKNOWN"], [400,"FAILED"]]) {
    context.requestAuth = async () => ({ok:false,status});
    assert.equal(await context.registerShippingCsvRow(row), expected);
  }
  context.requestAuth = async () => ({ok:true});
  context.readJson = async () => ({});
  assert.equal(await context.registerShippingCsvRow(row), "UNKNOWN");
  context.requestAuth = async () => { throw Object.assign(new Error("CSRF"), {code:"CSRF_INVALID"}); };
  assert.equal(await context.registerShippingCsvRow(row), "DENIED");
});
