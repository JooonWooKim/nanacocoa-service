const {test} = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const source = fs.readFileSync("src/main/resources/static/product-discovery.js", "utf8");

class Element {
  constructor() { this.value = ""; this.hidden = false; this.events = {}; this.children = []; this.attributes = {}; }
  addEventListener(type, handler) { this.events[type] = handler; }
  setAttribute(key, value) { this.attributes[key] = value; }
  replaceChildren(...children) { this.children = children; }
  focus() { this.focused = true; }
  contains(node) { return this.children.includes(node); }
}
const response = (data, status = 200) => ({status, ok: status === 200, body: {data}});
const page = (name, page = 1, totalPages = 2) =>
  response({items: name ? [{name}] : [], page, totalPages, totalItems: totalPages ? 25 : 0});
const tick = () => new Promise(resolve => setImmediate(resolve));

function harness(path, search) {
  const elements = {};
  for (const name of ["form", "count", "state", "retry", "recover", "pagination", "categories", "sort"]) {
    elements["data-discovery-" + name] = new Element();
  }
  for (const name of ["products-grid", "products-total", "page-previous", "page-next", "page-position"]) {
    elements["data-" + name] = new Element();
  }
  const find = selector => elements[selector.slice(1, -1)];
  const header = new Element();
  const close = new Element();
  const form = elements["data-discovery-form"];
  form.elements = {q: new Element()};
  form.hidden = true;
  form.querySelector = () => close;
  form.requestSubmit = () => form.events.submit({preventDefault() {}});
  const location = new URL(path, "http://example.test");
  const events = {};
  const calls = [];
  const window = {
    location, history: {
      pushState: (_state, _title, url) => { location.href = new URL(url, location).href; },
      replaceState: (_state, _title, url) => { location.href = new URL(url, location).href; },
    },
    addEventListener: (type, handler) => { events[type] = handler; },
  };
  vm.runInNewContext(source, {
    AbortController, URLSearchParams, URL, window,
    document: {
      querySelector: selector => selector === "[data-products-page]" ? {querySelector: find}
        : selector === "[data-discovery-form]" ? form : header,
      createElement: () => new Element(),
      addEventListener: (type, handler) => { events["document-" + type] = handler; },
    },
    renderDiscoveryCategoryLinks: () => {},
    createProductCard: product => product.name,
    readJson: async result => result.body,
    requestAuth: async (url, options) => {
      if (url === "/api/products/categories") return response([{id: 2, name: "볼"}]);
      calls.push({url, signal: options.signal});
      return search(url);
    },
  });
  return {elements, form, header, close, location, events, calls, node: name => elements["data-discovery-" + name]};
}

test("URL 상태와 페이지 이동을 복원하고 새 검색에서 첫 페이지로 이동한다", async () => {
  const h = harness("/products.html?q=old&category=2&page=2", url => page(url.includes("page=2") ? "둘째" : "첫째"));
  await tick();
  assert.equal(h.form.elements.q.value, "old");
  assert.equal(h.node("categories").children[1].attributes["aria-pressed"], "true");
  assert.deepEqual(h.elements["data-products-grid"].children, ["둘째"]);
  h.form.elements.q.value = "  새 검색 ";
  h.form.events.submit({preventDefault() {}});
  await tick();
  assert.equal(h.location.searchParams.get("q"), "새 검색");
  assert.equal(h.location.searchParams.has("page"), false);
  h.elements["data-page-next"].onclick();
  await tick();
  assert.equal(h.location.searchParams.get("page"), "2");
  h.location.search = "?q=old&category=2&page=2";
  h.events.popstate();
  await tick();
  assert.equal(h.form.elements.q.value, "old");
});

test("늦은 응답이 현재 검색 결과를 덮어쓰지 않는다", async () => {
  let resolveOld;
  const h = harness("/products.html?q=old", url => url.includes("old")
    ? new Promise(resolve => { resolveOld = resolve; }) : page("새 결과"));
  h.form.elements.q.value = "fresh";
  h.form.events.submit({preventDefault() {}});
  await tick();
  resolveOld(page("이전 결과"));
  await tick();
  assert.equal(h.calls[0].signal.aborted, true);
  assert.deepEqual(h.elements["data-products-grid"].children, ["새 결과"]);
});

test("실패 시 총계를 숨기고 동일 조건으로 재시도한다", async () => {
  let tries = 0;
  const h = harness("/products.html?q=keep&category=2", () => ++tries === 1 ? response(null, 500) : page(null, 1, 0));
  await tick();
  assert.equal(h.node("count").hidden, true);
  assert.equal(h.node("retry").hidden, false);
  h.node("retry").events.click();
  await tick();
  assert.equal(h.calls[0].url, h.calls[1].url);
  assert.match(h.node("state").textContent, /조건에 맞는 상품이 없습니다/);
  assert.equal(h.elements["data-products-total"].textContent, "0");
});

test("숨긴 분류와 범위 밖 페이지는 별도의 복구 동선을 제공한다", async () => {
  const h = harness("/products.html?category=7", url => url.includes("category=7")
    ? {status: 404, ok: false, body: {code: "PRODUCTS_08"}} : page("전체 상품"));
  await tick();
  assert.match(h.node("state").textContent, /카테고리를 이용할 수 없습니다/);
  h.node("recover").onclick();
  await tick();
  assert.equal(h.location.search, "");
  const out = harness("/products.html?q=keep&category=2&page=9", () => page(null, 9, 2));
  await tick();
  assert.equal(out.node("recover").textContent, "첫 페이지로 이동");
  out.node("recover").onclick();
  assert.equal(out.location.searchParams.get("category"), "2");
  assert.equal(out.location.searchParams.has("page"), false);
});

test("헤더 검색 열기·취소는 조회하지 않고 제출만 적용 조건을 유지해 검색한다", async () => {
  const h = harness("/products.html?q=keep&category=2&sort=PRICE_ASC&page=2", () => page("결과"));
  await tick();
  h.header.events.click();
  assert.equal(h.form.hidden, false);
  assert.equal(h.form.elements.q.focused, true);
  assert.equal(h.location.hash, "#product-search");
  assert.equal(h.header.attributes["aria-expanded"], "true");
  h.form.elements.q.value = "취소할 초안";
  h.events["document-keydown"]({key: "Escape", preventDefault() {}});
  assert.equal(h.form.hidden, true);
  assert.equal(h.header.focused, true);
  assert.equal(h.form.elements.q.value, "keep");
  assert.equal(h.calls.length, 1);
  h.header.events.click();
  h.form.elements.q.value = "  새 검색  ";
  h.header.events.click();
  await tick();
  assert.equal(h.form.hidden, true);
  assert.equal(h.location.searchParams.get("q"), "새 검색");
  assert.equal(h.location.searchParams.get("category"), "2");
  assert.equal(h.location.searchParams.get("sort"), "PRICE_ASC");
  assert.equal(h.location.searchParams.has("page"), false);
  assert.equal(h.location.hash, "");
});

test("카테고리·정렬 변경은 검색 초안을 적용하지 않고 적용된 URL 조건을 유지한다", async () => {
  const h = harness("/products.html?q=keep&category=2&sort=PRICE_DESC&page=2", () => page("결과"));
  await tick();
  h.header.events.click();
  h.form.elements.q.value = "미제출 검색";
  h.node("categories").children[0].events.click();
  await tick();
  assert.equal(h.location.searchParams.get("q"), "keep");
  assert.equal(h.location.searchParams.has("category"), false);
  assert.equal(h.location.searchParams.get("sort"), "PRICE_DESC");
  assert.equal(h.location.searchParams.has("page"), false);
  h.node("sort").value = "PRICE_ASC";
  h.node("sort").events.change();
  await tick();
  assert.equal(h.location.searchParams.get("q"), "keep");
  assert.equal(h.location.searchParams.get("sort"), "PRICE_ASC");
  h.elements["data-page-next"].onclick();
  await tick();
  assert.equal(h.location.searchParams.get("sort"), "PRICE_ASC");
  assert.equal(h.location.searchParams.get("page"), "2");
  h.node("sort").value = "NEWEST";
  h.node("sort").events.change();
  assert.equal(h.location.searchParams.has("sort"), false);
  assert.equal(h.location.searchParams.has("page"), false);
});

test("기존 검색 해시 링크와 뒤로가기 복원은 패널과 정렬을 복원한다", async () => {
  const h = harness("/products.html?sort=PRICE_DESC#product-search", () => page("결과"));
  await tick();
  assert.equal(h.form.hidden, false);
  assert.equal(h.node("sort").value, "PRICE_DESC");
  h.close.events.click();
  assert.equal(h.location.hash, "");
  h.location.href = "http://example.test/products.html?q=복원&sort=PRICE_ASC#product-search";
  h.events.popstate();
  await tick();
  assert.equal(h.form.hidden, false);
  assert.equal(h.form.elements.q.value, "복원");
  assert.equal(h.node("sort").value, "PRICE_ASC");
  h.form.elements.q.value = "   ";
  h.form.events.submit({preventDefault() {}});
  assert.equal(h.location.searchParams.has("q"), false);
  assert.equal(h.location.searchParams.get("sort"), "PRICE_ASC");
});
