const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const source = fs.readFileSync("src/main/resources/static/script.js", "utf8");
const helper = source.slice(source.indexOf("function setupCheckoutAgreements"), source.indexOf("async function initCheckoutPage"));

class Control {
  checked = true;
  events = {};

  addEventListener(type, handler) { this.events[type] = handler; }
  getAttribute() { return "checkout-terms-privacy"; }
  focus() { this.focused = true; }
  showModal() { this.open = true; }
  close() { this.open = false; this.events.close(); }

  change(checked) {
    this.checked = checked;
    this.events.change();
  }
}

function checkoutAgreements() {
  const all = new Control();
  const required = Array.from({ length: 4 }, () => new Control());
  const purchase = required[3];
  const opener = new Control();
  const dialog = new Control();
  const form = {
    querySelector: (selector) => ({
      "[data-checkout-consent-all]": all,
      "[data-checkout-purchase-consent]": purchase,
    })[selector],
    querySelectorAll: (selector) => ({
      "[data-checkout-required-consent]": required,
      "[data-checkout-terms-open]": [opener],
    })[selector],
  };
  const page = {
    querySelector: (selector) => selector === "#checkout-terms-privacy" ? dialog : null,
  };
  const setup = vm.runInNewContext(`${helper}\nsetupCheckoutAgreements`);
  return { all, required, purchase, opener, dialog, clearPurchase: setup(form, page) };
}

test("checkout resets restored checks and keeps individual and overall agreement in sync", () => {
  const { all, required, clearPurchase } = checkoutAgreements();
  assert.equal(all.checked, false);
  assert.ok(required.every((input) => !input.checked));
  required[0].change(true);
  assert.equal(all.indeterminate, true);
  all.change(true);
  assert.ok(required.every((input) => input.checked));
  assert.equal(all.indeterminate, false);

  clearPurchase();
  assert.deepEqual(required.map((input) => input.checked), [true, true, true, false]);
  assert.equal(all.checked, false);
  assert.equal(all.indeterminate, true);
  required[3].change(true);
  assert.equal(all.checked, true);
  all.change(false);
  assert.ok(required.every((input) => !input.checked));
});

test("viewing terms preserves agreement and restores focus when the backdrop closes the dialog", () => {
  const { required, opener, dialog } = checkoutAgreements();
  opener.events.click();
  assert.equal(dialog.open, true);
  dialog.events.click({ target: new Control() });
  assert.equal(dialog.open, true);
  dialog.events.click({ target: dialog });
  assert.equal(dialog.open, false);
  assert.equal(opener.focused, true);
  assert.ok(required.every((input) => !input.checked));
});
