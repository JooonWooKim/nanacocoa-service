const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const script = fs.readFileSync(path.join(__dirname, "../../main/resources/static/script.js"), "utf8");
const login = script.slice(script.indexOf("function initLoginPage()"), script.indexOf("function initSignupPage()"));

for (const [code, expected] of [
  ["AUTH_07", "이메일 또는 비밀번호가 올바르지 않습니다."],
  ["AUTH_06", "로그인 시도가 많습니다. 잠시 후 다시 시도해주세요."],
  ["MEMBER_01", "로그인할 수 없습니다. 잠시 후 다시 시도해 주세요."],
]) {
  test(`로그인 실패 ${code} 안내는 계정 존재를 밝히거나 자동 재시도하지 않는다`, async () => {
    const button = { textContent: "로그인" };
    let submit, message;
    const requests = [];
    const form = {
      querySelector: () => button,
      addEventListener: (type, handler) => { if (type === "submit") submit = handler; },
    };
    vm.runInNewContext(login + "\ninitLoginPage();", {
      document: {
        querySelector: (selector) => selector === "[data-login-form]" ? form : null,
        querySelectorAll: () => [],
      },
      FormData: class {
        get(key) { return key === "email" ? " test@example.test " : " secret "; }
      },
      authApi: { login: "/api/auth/login" },
      requestAuth: async (_, options) => {
        requests.push(JSON.parse(options.body));
        return { ok: false };
      },
      readJson: async () => ({ code, message: "이미 등록된 이메일입니다" }),
      setAuthMessage: (value) => { message = value; },
    });
    await submit({ preventDefault() {} });
    assert.deepEqual(requests, [{ email: "test@example.test", password: " secret " }]);
    assert.equal(message, expected);
    assert.equal(button.disabled, false);
    assert.equal(button.textContent, "로그인");
  });
}
