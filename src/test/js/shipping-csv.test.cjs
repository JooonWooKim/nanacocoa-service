const assert = require("node:assert/strict");
const fs = require("node:fs");
const test = require("node:test");
const vm = require("node:vm");

const context = vm.createContext({});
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
