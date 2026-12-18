const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const source = fs.readFileSync("src/main/resources/static/script.js", "utf8");
const handlers = source.slice(source.indexOf("function redirectMypageVerification("),
                              source.indexOf("async function initMyPage("));

test("뒤로 가기 복원 시 입력을 지우고 다시 조회하며 AUTH_03만 본인 확인으로 이동한다", () => {
  const events = {};
  const actions = [];
  const context = vm.createContext({
    window: {
      addEventListener(name, callback) { events[name] = callback; },
      location: { reload: () => actions.push("reload"), replace: url => actions.push(url) },
    },
  });
  vm.runInContext(handlers, context);
  const content = {hidden: false};
  const input = {value: "fixture", checked: true};
  context.protectMypageHistory({querySelectorAll: () => [input]}, content);
  events.pageshow({persisted: false});
  assert.deepEqual(actions, []);
  events.pagehide();
  assert.equal(content.hidden, true);
  assert.deepEqual(input, {value: "", checked: false});
  events.pageshow({persisted: true});
  assert.equal(context.redirectMypageVerification({status: 403}, {code: "AUTH_02"}), false);
  assert.equal(context.redirectMypageVerification({status: 403}, {code: "AUTH_03"}), true);
  assert.deepEqual(actions, ["reload", "mypage-verify.html"]);
});

test("본인 확인은 헤더와 JSON 본문으로 보내고 차단 시 비밀번호를 비운다", async () => {
  const input = {value: "fixture", focus() {}};
  let submit;
  const form = {
    elements: {currentPassword: input},
    reportValidity: () => true,
    addEventListener(name, listener) { if (name === "submit") submit = listener; },
  };
  const button = {};
  const page = {querySelector: selector => ({
    "[data-verification-form]": form, "[data-verification-submit]": button,
  }[selector] || {})};
  let sent, message;
  const context = vm.createContext({
    document: {querySelector: () => page},
    window: {addEventListener() {}},
    membersApi: {verification: "/api/members/me/verification"},
    loadAuthSession: async () => ({authenticated: true}),
    requestAuth: async (url, options) => {
      sent = {url, ...options};
      return {status: 429, ok: false};
    },
    readJson: async () => ({code: "AUTH_04", error: "잠시 후 다시 시도하세요"}),
    setMypageMessage: (_, text) => { message = text; },
  });
  vm.runInContext(handlers, context);
  await context.initMypageVerification();
  await submit({preventDefault() {}});
  assert.equal(sent.url, "/api/members/me/verification");
  assert.equal(sent.method, "POST");
  assert.equal(sent.headers["X-Mypage-Verification"], "1");
  assert.deepEqual(JSON.parse(sent.body), {currentPassword: "fixture"});
  assert.equal(message, "잠시 후 다시 시도하세요");
  assert.equal(input.value, "");
  assert.equal(button.disabled, false);
});
