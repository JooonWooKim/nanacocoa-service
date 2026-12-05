(() => {
  const page = document.querySelector("[data-faq-editor]");
  if (!page) return;

  const select = name => page.querySelector(`[data-editor-${name}]`);
  const endpoint = "/api/admin/support/faq/draft";
  const policyHref = "policies.html?document=SHIPPING_RETURN";
  const maxRows = 24;
  const draftForm = select("form");
  const controls = select("controls");
  const rows = select("rows");
  const preview = select("preview");
  const status = select("status");
  const panel = select("panel");
  const login = select("login");
  const retry = select("retry");
  const download = select("download");
  const reload = select("reload");
  let state = null;
  let entries = [];
  let basedOn;
  let account = null;
  let active;
  let conflict = false;
  const protectedItems = new WeakMap();

  const original = id => state.published.find(item => item.id === id);
  const dirty = () => JSON.stringify(entries) !== JSON.stringify(state.items) || basedOn !== state.draftCatalogRevision;

  function copy(items) {
    return items.map(item => {
      const cloned = {...item};
      const published = original(item.id);
      if (published) protectedItems.set(cloned, published);
      return cloned;
    });
  }

  function element(tag, text) {
    const node = document.createElement(tag);
    node.textContent = text;
    return node;
  }

  function drawPreview() {
    preview.replaceChildren(...entries.map(entry => {
      const item = element("li", "");
      const answer = element("p", entry.answer);
      answer.className = "support-text";
      item.append(element("h3", entry.question), answer);
      if (entry.policyHref === policyHref) appendLink(item, "배송·취소·반품 안내", policyHref);
      if (entry.id === "recover-account") appendLink(item, "비밀번호 찾기 바로가기", "password-recovery.html");
      if (entry.id === "inquiry-answer") appendLink(item, "내 문의 확인하기", "support-inquiries.html");
      return item;
    }));
    if (entries.length === 0) preview.append(element("li", "표시할 문답이 없습니다."));
  }

  function appendLink(parent, text, href) {
    const link = element("a", text);
    link.href = href;
    parent.append(link);
  }

  function update() {
    const stale = basedOn !== state.catalogRevision;
    select("stale").hidden = !stale;
    select("add").disabled = entries.length >= maxRows;
    select("save").disabled = stale || conflict || (!dirty() && state.revision > 0);
    download.disabled = stale || conflict || dirty() || state.revision === 0;
    select("published").disabled = conflict;
    reload.textContent = dirty() ? "편집 내용을 최신 초안으로 교체" : "최신 초안 불러오기";
    drawPreview();
  }

  function drawEditor() {
    rows.replaceChildren(...entries.map((entry, index) => {
      const row = select("row").content.firstElementChild.cloneNode(true);
      const id = row.querySelector('[name="id"]');
      const question = row.querySelector('[name="question"]');
      const answer = row.querySelector('[name="answer"]');
      const policy = row.querySelector('[name="policy"]');
      const fixed = protectedItems.get(entry);
      const error = row.querySelector("[data-row-error]");
      error.id = `faq-draft-error-${index}`;
      id.readOnly = Boolean(fixed);
      id.value = entry.id;
      question.value = entry.question;
      answer.value = entry.answer;
      policy.checked = entry.policyHref === policyHref;
      policy.disabled = Boolean(fixed?.policyHref);

      for (const field of [id, question, answer, policy]) field.setAttribute("aria-describedby", error.id);
      row.addEventListener("input", () => {
        const proposedId = id.value.trim();
        entry.id = fixed ? fixed.id : proposedId;
        entry.question = question.value;
        entry.answer = answer.value;
        entry.policyHref = policy.checked ? policyHref : null;
        error.hidden = true;
        update();
      });
      for (const [action, target, unavailable] of [["up", index - 1, index === 0],
        ["down", index + 1, index === entries.length - 1], ["remove", index, Boolean(fixed)]]) {
        const button = row.querySelector(`[data-row-action="${action}"]`);
        button.disabled = unavailable;
        button.addEventListener("click", () => {
          entries.splice(index, 1);
          if (action !== "remove") entries.splice(target, 0, entry);
          drawEditor();
          const focused = rows.children[Math.min(target, entries.length - 1)];
          (focused?.querySelector('[name="question"]') ?? select("add")).focus();
        });
      }
      return row;
    }));
    update();
  }

  function valid() {
    const counts = new Map();
    for (const entry of entries) counts.set(entry.id, (counts.get(entry.id) ?? 0) + 1);
    let firstError;
    for (const [index, entry] of entries.entries()) {
      const row = rows.children[index];
      const error = row.querySelector("[data-row-error]");
      let invalid;
      if (!original(entry.id) && !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(entry.id)) {
        invalid = ["id", "문답 ID는 소문자와 숫자로 쓰고 단어 사이는 하이픈으로 연결해 주세요."];
      } else if (counts.get(entry.id) > 1 && !protectedItems.has(entry)) {
        invalid = ["id", "이미 사용한 문답 ID입니다."];
      } else if (!entry.question.trim()) {
        invalid = ["question", "질문을 입력해 주세요."];
      } else if (!entry.answer.trim()) {
        invalid = ["answer", "답변을 입력해 주세요."];
      }
      error.hidden = !invalid;
      error.textContent = invalid?.[1] ?? "";
      if (invalid && !firstError) firstError = row.querySelector(`[name="${invalid[0]}"]`);
    }
    firstError?.focus();
    return !firstError;
  }

  async function call(url, signal, options) {
    const response = await requestAuth(url, {signal, cache: "no-store", ...options});
    if (response.ok) return response;
    const error = await readJson(response);
    throw Object.assign(new Error(error.error), {status: response.status, code: error.code});
  }

  async function session(signal) {
    const response = await call("/api/auth/session", signal);
    const user = await readJson(response);
    if (!user.authenticated || !user.admin || !user.checkoutAccount || account && account !== user.checkoutAccount) {
      throw Object.assign(new Error(), {status: user.authenticated ? 403 : 401});
    }
    if (!signal?.aborted) account = user.checkoutAccount;
  }

  function clearPrivate() {
    active?.abort();
    active = null;
    state = null;
    account = null;
    entries = [];
    rows.replaceChildren();
    preview.replaceChildren();
    retry.disabled = controls.disabled = false;
    panel.hidden = true;
  }

  function showFailure(error, fallback) {
    if (error.status === 401 || error.status === 403 || error.code === "SUPPORT_05") {
      clearPrivate();
      login.hidden = false;
      retry.hidden = true;
      status.textContent = "운영자 로그인 상태를 다시 확인해 주세요.";
      return;
    }
    if (error.status === 409) {
      conflict = true;
      if (state) update();
    }
    retry.hidden = state !== null;
    status.textContent = error.status && error.message ? error.message : fallback;
  }

  async function run(action, fallback) {
    if (active) return;
    active = new AbortController();
    const {signal} = active;
    retry.disabled = controls.disabled = true;
    try {
      await session(signal);
      if (!signal.aborted) await action(signal);
    } catch (error) {
      if (!signal.aborted) showFailure(error, fallback);
    } finally {
      if (!signal.aborted) {
        active = null;
        retry.disabled = controls.disabled = false;
      }
    }
  }

  function display(result) {
    state = result;
    basedOn = result.draftCatalogRevision;
    entries = copy(result.items);
    conflict = false;
    panel.hidden = false;
    login.hidden = retry.hidden = true;
    drawEditor();
  }

  function load() {
    return run(async signal => {
      const result = await readJson(await call(endpoint, signal));
      if (signal.aborted) return;
      await session(signal);
      if (signal.aborted) return;
      display(result.data);
      status.textContent = "";
    }, "FAQ 초안을 불러오지 못했습니다.");
  }

  select("add").addEventListener("click", () => {
    entries.push({id: "", question: "", answer: "", policyHref: null});
    drawEditor();
    rows.lastElementChild.querySelector('[name="id"]').focus();
  });
  select("published").addEventListener("click", () => {
    entries = copy(state.published);
    basedOn = state.catalogRevision;
    drawEditor();
    status.textContent = "공개본을 불러왔습니다. 저장하면 공용 초안에 반영됩니다.";
  });
  reload.addEventListener("click", load);
  retry.addEventListener("click", load);
  draftForm.addEventListener("submit", event => {
    event.preventDefault();
    if (!state || select("save").disabled || !valid()) return;
    run(async signal => {
      const result = await readJson(await call(endpoint, signal, {method: "PUT",
        headers: {"X-Checkout-Account": account},
        body: JSON.stringify({revision: state.revision, catalogRevision: basedOn, items: entries}),
      }));
      if (signal.aborted) return;
      await session(signal);
      if (signal.aborted) return;
      display(result.data);
      status.textContent = "FAQ 초안을 저장했습니다.";
    }, "초안을 저장하지 못했습니다. 입력 내용은 그대로 있습니다.");
  });
  download.addEventListener("click", () => run(async signal => {
    const response = await call(`${endpoint}/export?revision=${state.revision}`, signal);
    const contents = await response.blob();
    if (signal.aborted) return;
    await session(signal);
    if (signal.aborted) return;
    const url = URL.createObjectURL(contents);
    const link = element("a", "");
    link.href = url;
    link.download = "faq.json";
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    status.textContent = "검토용 faq.json을 내려받았습니다.";
  }, "FAQ 초안을 내려받지 못했습니다."));

  window.addEventListener("focus", () => {
    if (account && !active) run(signal => session(signal), "로그인 상태를 확인하지 못했습니다.");
  });
  window.addEventListener("pagehide", clearPrivate);
  window.addEventListener("pageshow", event => { if (event.persisted) load(); });
  load();
})();
