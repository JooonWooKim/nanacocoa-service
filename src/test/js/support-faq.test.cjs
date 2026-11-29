const {test} = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const source = fs.readFileSync("src/main/resources/static/customer-support.js", "utf8");
const rows = JSON.parse(fs.readFileSync("src/main/resources/support/faq.json", "utf8"));
const tick = () => new Promise(resolve => setImmediate(resolve));

function harness(respond = () => ({ok: true, data: rows}), hash = "", historyLength = 2, navigation, referrer = "") {
  const elements = [];
  let focused;
  const scrolled = [];
  class Element {
    constructor(tag) { this.tag = tag; elements.push(this); }
    children = [];
    attributes = {};
    events = {};
    hidden = false;
    textContent = "";
    append(...children) { this.children.push(...children); }
    replaceChildren(...children) { this.children = children; }
    setAttribute(key, value) { this.attributes[key] = value; }
    addEventListener(type, callback) { this.events[type] = callback; }
    contains(node) { return this.children.some(child => child === node || child.contains(node)); }
    focus() { focused = this; }
    scrollIntoView() { scrolled.push(this.id); }
  }
  const nodes = new Map();
  const node = selector => {
    if (!nodes.has(selector)) nodes.set(selector, new Element("div"));
    return nodes.get(selector);
  };
  const root = {querySelector: node};
  const events = {};
  const calls = [];
  const replacements = [];
  const navigations = [];
  let backCount = 0;
  const location = {hash, assign: url => navigations.push(url)};
  const history = {
    state: {preserved: true}, length: historyLength,
    back: () => backCount++,
    replaceState: (state, unused, url) => {
      replacements.push({state, url});
      location.hash = new URL(url, "https://example.test/support.html").hash;
    },
  };
  vm.runInNewContext(source, {
    document: {
      referrer,
      querySelector: selector => selector === "[data-support-faq]" ? root
        : selector === "[data-faq-back]" ? node(selector) : null,
      createElement: tag => new Element(tag),
      getElementById: id => elements.find(element => element.id === id && node("[data-faq-list]").contains(element)),
    },
    window: {location, history, navigation, addEventListener: (type, callback) => { events[type] = callback; }},
    requestAuth: async (url, options) => { calls.push({url, options}); return respond(); },
    readJson: async response => response,
  });
  const click = (anchor, options = {}) => {
    let prevented = false;
    anchor.events.click({button: 0, preventDefault() { prevented = true; }, ...options});
    return prevented;
  };
  return {node, events, calls, location, history, replacements, navigations, scrolled, click,
    get focused() { return focused; }, get backCount() { return backCount; }};
}

test("공개 FAQ로 목차·안내·기존 복구와 문의 링크를 렌더링한다", async () => {
  const h = harness();
  await tick();
  const articles = h.node("[data-faq-list]").children;
  const questions = h.node("[data-faq-questions]").children;
  assert.equal(questions.length, rows.length);
  for (const [i, row] of rows.entries()) {
    assert.equal(questions[i].children[0].textContent, row.question);
    assert.equal(questions[i].children[0].href, "#faq-" + row.id);
    assert.equal(articles[i].children[1].textContent, row.answer);
    assert.equal(articles[i].attributes["aria-labelledby"], articles[i].children[0].id);
  }
  assert.equal(articles[0].children[2].href, "password-recovery.html");
  assert.equal(articles[2].children[2].href, "policies.html?document=SHIPPING_RETURN");
  assert.equal(articles[3].children[2].href, "support-inquiries.html");
  assert.equal(h.node("[data-faq-index]").hidden, false);
  assert.equal(h.node("[data-faq-list]").attributes["aria-busy"], "false");
  assert.equal(h.calls.length, 1);
  assert.equal(h.calls[0].url, "/api/support/faq");
});

test("목차는 방문 기록을 추가하지 않고 답변으로 초점을 옮기며 수정키 클릭은 보존한다", async () => {
  const h = harness();
  await tick();
  const anchor = h.node("[data-faq-questions]").children[0].children[0];
  assert.equal(h.click(anchor, {ctrlKey: true}), false);
  assert.equal(h.click(anchor, {metaKey: true}), false);
  assert.equal(h.click(anchor, {button: 1}), false);
  assert.equal(h.replacements.length, 0);
  assert.equal(h.click(anchor), true);
  assert.equal(h.history.length, 2);
  assert.equal(h.replacements[0].state, h.history.state);
  assert.equal(h.location.hash, "#faq-recover-account");
  assert.equal(h.focused.id, "faq-recover-account");
  assert.deepEqual(h.scrolled, ["faq-recover-account"]);
  h.node("[data-faq-back]").events.click();
  assert.equal(h.backCount, 1);
});

test("안내 주소 직접 진입·해시 변경은 조회 완료 후 이동하며 잘못된 주소는 무시한다", async () => {
  let resolve;
  const h = harness(() => new Promise(done => { resolve = done; }), "#faq-order-status");
  assert.equal(h.scrolled.length, 0);
  resolve({ok: true, data: rows});
  await tick();
  assert.deepEqual(h.scrolled, ["faq-order-status"]);
  h.location.hash = "#faq-inquiry-answer";
  h.events.hashchange();
  assert.equal(h.focused.id, "faq-inquiry-answer");
  for (const hash of ["#unknown", "#%E0%A4%A", "#faq-title"]) {
    h.location.hash = hash;
    assert.doesNotThrow(h.events.hashchange);
  }
  assert.equal(h.scrolled.length, 2);
});

test("로드 실패 후 재시도로 목차와 직접 링크를 복구하고 빈 목록을 구분한다", async () => {
  let response = {ok: false, error: "조회 실패"};
  const h = harness(() => response, "#faq-recover-account");
  await tick();
  assert.equal(h.node("[data-faq-status]").textContent, "FAQ를 불러오지 못했습니다.");
  assert.equal(h.node("[data-faq-retry]").hidden, false);
  assert.equal(h.node("[data-faq-index]").hidden, true);
  assert.equal(h.node("[data-faq-questions]").children.length, 0);
  assert.equal(h.node("[data-faq-list]").children.length, 0);
  response = {ok: true, data: rows};
  await h.node("[data-faq-retry]").events.click();
  assert.equal(h.node("[data-faq-retry]").hidden, true);
  assert.equal(h.node("[data-faq-index]").hidden, false);
  assert.equal(h.focused.id, "faq-recover-account");
  response = {ok: true, data: []};
  await h.node("[data-faq-retry]").events.click();
  assert.equal(h.node("[data-faq-status]").textContent, "게시된 FAQ가 없습니다.");
  assert.equal(h.node("[data-faq-index]").hidden, true);
  assert.equal(h.node("[data-faq-questions]").children.length, 0);
  assert.equal(h.node("[data-faq-list]").children.length, 0);
});

test("이전 방문 기록이 없으면 뒤로가기 버튼은 메인으로 이동한다", async () => {
  const h = harness(undefined, "", 1);
  await tick();
  h.node("[data-faq-back]").events.click();
  assert.deepEqual(h.navigations, ["index.html"]);
  assert.equal(h.backCount, 0);
});

test("새 탭의 빈 페이지 기록은 건너뛰고 외부에서 들어온 이전 페이지는 보존한다", async () => {
  const direct = harness(undefined, "", 2, {canGoBack: false});
  const external = harness(undefined, "", 2, {canGoBack: false}, "https://example.test/help");
  await tick();
  direct.node("[data-faq-back]").events.click();
  assert.deepEqual(direct.navigations, ["index.html"]);
  assert.equal(direct.backCount, 0);
  external.node("[data-faq-back]").events.click();
  assert.equal(external.backCount, 1);
});
