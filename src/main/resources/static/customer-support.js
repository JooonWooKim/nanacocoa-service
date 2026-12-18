(() => {
  const faq = document.querySelector("[data-support-faq]");
  const page = document.querySelector("[data-support-inquiries]");
  if (!faq && !page) return;

  function element(tag, text, className) {
    const node = document.createElement(tag);
    node.textContent = text;
    if (className) node.className = className;
    return node;
  }

  async function checked(response) {
    if (!response.ok) {
      const body = await readJson(response);
      const error = new Error(body.error || "요청을 처리하지 못했습니다.");
      error.status = response.status;
      error.code = body.code;
      throw error;
    }
    return response;
  }

  async function call(url, options = {}) {
    const body = await readJson(await checked(await requestAuth(url, {cache: "no-store", ...options})));
    return url === "/api/auth/session" ? body : body.data;
  }

  if (faq) {
    const status = faq.querySelector("[data-faq-status]");
    const list = faq.querySelector("[data-faq-list]");
    const retry = faq.querySelector("[data-faq-retry]");
    const index = faq.querySelector("[data-faq-index]");
    const questions = faq.querySelector("[data-faq-questions]");

    function showAnswer(hash) {
      let id;
      try { id = decodeURIComponent(hash.slice(1)); }
      catch { return; }
      const answer = document.getElementById(id);
      if (!answer || !list.contains(answer)) return;
      answer.focus({preventScroll: true});
      answer.scrollIntoView({block: "start"});
    }

    document.querySelector("[data-faq-back]").addEventListener("click", () => {
      // 새 탭의 about:blank도 history.length에 포함되는 브라우저를 구분한다.
      const canGoBack = window.history.length > 1
        && (window.navigation?.canGoBack !== false || Boolean(document.referrer));
      if (canGoBack) window.history.back();
      else window.location.assign("index.html");
    });
    window.addEventListener("hashchange", () => showAnswer(window.location.hash));

    async function load() {
      retry.hidden = true;
      index.hidden = true;
      questions.replaceChildren();
      list.replaceChildren();
      list.setAttribute("aria-busy", "true");
      status.textContent = "FAQ를 불러오는 중입니다.";
      try {
        const rows = await call("/api/support/faq");
        if (!Array.isArray(rows)) throw new Error();
        const links = [];
        list.replaceChildren(...rows.map(row => {
          const item = element("article", "", "support-faq-answer");
          item.id = "faq-" + row.id;
          item.tabIndex = -1;
          item.setAttribute("aria-labelledby", item.id + "-title");
          const heading = element("h2", row.question);
          heading.id = item.id + "-title";
          item.append(heading, element("p", row.answer, "support-text"));

          const question = element("li", "");
          const anchor = element("a", row.question);
          anchor.href = "#" + encodeURIComponent(item.id);
          anchor.addEventListener("click", event => {
            if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
            event.preventDefault();
            // 목차 이동이 이전 페이지로 돌아가기를 방해하지 않도록 기록을 교체한다.
            window.history.replaceState(window.history.state, "", anchor.href);
            showAnswer(window.location.hash);
          });
          question.append(anchor);
          links.push(question);

          if (row.policyHref === "policies.html?document=SHIPPING_RETURN") {
            const link = element("a", "배송·취소·반품 안내");
            link.href = row.policyHref;
            item.append(link);
          }
          if (row.id === "recover-account" || row.id === "inquiry-answer") {
            const recovery = row.id === "recover-account";
            const link = element("a", recovery ? "비밀번호 찾기 바로가기" : "내 문의 확인하기");
            link.href = recovery ? "password-recovery.html" : "support-inquiries.html";
            item.append(link);
          }
          return item;
        }));
        questions.replaceChildren(...links);
        index.hidden = rows.length === 0;
        status.textContent = rows.length ? "" : "게시된 FAQ가 없습니다.";
        showAnswer(window.location.hash);
      } catch {
        list.replaceChildren();
        status.textContent = "FAQ를 불러오지 못했습니다.";
        retry.hidden = false;
      } finally {
        list.setAttribute("aria-busy", "false");
      }
    }
    retry.addEventListener("click", load);
    load();
    return;
  }

  const admin = page.dataset.supportInquiries === "admin";
  const endpoint = admin ? "/api/admin/support/inquiries" : "/api/support/inquiries";
  const status = page.querySelector("[data-support-status]");
  const login = page.querySelector("[data-support-login]");
  const panel = page.querySelector("[data-support-private]");
  const list = page.querySelector("[data-support-list]");
  const detail = page.querySelector("[data-support-detail]");
  const previous = page.querySelector("[data-support-prev]");
  const next = page.querySelector("[data-support-next]");
  const create = page.querySelector("[data-support-create]");
  const photoInput = create?.elements.photo;
  const preview = photoInput && create.querySelector("[data-support-photo-preview]");
  const removePhoto = photoInput && create.querySelector("[data-support-photo-remove]");
  const photoFeedback = photoInput && create.querySelector("[data-support-photo-feedback]");
  const reply = page.querySelector("[data-support-reply]");
  const followUp = page.querySelector("[data-support-follow-up]");
  const followUpReply = page.querySelector("[data-support-follow-up-reply]");
  const filter = page.querySelector("[data-support-filter]");
  const refresh = page.querySelector("[data-support-refresh]");
  const linkedInquiryId = admin ? null : supportInquiryId(new URLSearchParams(window.location.search).get("inquiryId"));
  if (linkedInquiryId) login.href = "login.html?return=support-inquiries&inquiryId=" + linkedInquiryId;
  let pageNumber = 0;
  let orderPage = 0;
  let selectedId = null;
  let account = null;
  const submissions = new Map();
  let active;
  let busy = false;
  let previewUrl;
  let attachmentUrl;
  let attachmentRequest;

  function begin() {
    active?.abort();
    active = new AbortController();
    return active;
  }

  function clearDetail() {
    clearAttachment();
    selectedId = null;
    detail.replaceChildren();
    detail.hidden = true;
    for (const form of [reply, followUp, followUpReply]) {
      if (!form) continue;
      form.reset();
      form.hidden = true;
      form.querySelector('[type="submit"]').disabled = false;
      submissions.delete(form);
    }
  }

  function clearPrivate() {
    active?.abort();
    busy = false;
    clearDetail();
    panel.hidden = true;
    list.replaceChildren();
    if (create) {
      create.reset();
      clearPhotoSelection();
      lockPhotoSelection(false);
      create.elements.orderId.replaceChildren(new Option("연결하지 않음", ""));
      const orders = create.querySelector("[data-support-orders]");
      orders.disabled = orders.hidden = false;
      orders.textContent = "내 주문 불러오기";
      create.querySelector('[type="submit"]').disabled = false;
      create.querySelector("[data-support-order-status]").textContent = "";
    }
    account = null;
    submissions.clear();
    pageNumber = orderPage = 0;
  }

  function failure(error, fallback) {
    if (error.status === 401 || error.status === 403 || error.code === "SUPPORT_05") {
      clearPrivate();
      login.hidden = false;
      status.textContent = admin ? "운영자 권한을 다시 확인해주세요." : "로그인 상태가 바뀌었습니다. 다시 확인해주세요.";
      return;
    }
    status.textContent = error.message || fallback;
  }

  async function assertAccount(signal) {
    const session = await call("/api/auth/session", {signal});
    if (!session.authenticated || !session.checkoutAccount || admin && !session.admin
        || account && account !== session.checkoutAccount) {
      const denied = new Error();
      denied.status = 401;
      throw denied;
    }
    if (!signal.aborted) account = session.checkoutAccount;
  }

  function clearAttachment() {
    attachmentRequest?.abort();
    attachmentRequest = null;
    if (attachmentUrl) URL.revokeObjectURL(attachmentUrl);
    attachmentUrl = null;
  }

  function attachmentControls(id) {
    const section = element("section", "");
    const button = element("button", "첨부 사진 보기");
    button.type = "button";
    button.setAttribute("aria-expanded", "false");
    const image = element("img", "", "support-attachment-image");
    image.hidden = true;
    image.alt = "문의에 첨부된 사진";
    const feedback = element("p", "");
    feedback.setAttribute("role", "status");
    button.addEventListener("click", async () => {
      if (!image.hidden) {
        clearAttachment();
        image.removeAttribute("src");
        image.hidden = true;
        button.setAttribute("aria-expanded", "false");
        button.textContent = "첨부 사진 보기";
        return;
      }
      if (attachmentRequest) return;
      const request = new AbortController();
      attachmentRequest = request;
      const {signal} = request;
      button.disabled = true;
      feedback.textContent = "사진을 불러오는 중입니다.";
      try {
        await assertAccount(signal);
        if (signal.aborted) return;
        const response = await checked(await fetch(`${endpoint}/${encodeURIComponent(id)}/attachment`, {
          credentials: "same-origin", cache: "no-store", signal,
        }));
        const photo = await response.blob();
        if (!["image/jpeg", "image/png"].includes(photo.type)) throw new Error();
        if (signal.aborted) return;
        await assertAccount(signal);
        if (signal.aborted) return;
        attachmentUrl = URL.createObjectURL(photo);
        image.src = attachmentUrl;
        image.hidden = false;
        button.setAttribute("aria-expanded", "true");
        button.textContent = "첨부 사진 닫기";
        feedback.textContent = "";
      } catch (error) {
        if (signal.aborted) return;
        if (error.status === 401 || error.status === 403) failure(error);
        else feedback.textContent = "사진을 불러오지 못했습니다. 다시 시도해 주세요.";
      } finally {
        if (attachmentRequest === request) {
          attachmentRequest = null;
          button.disabled = false;
        }
      }
    });
    section.append(button, image, feedback);
    return section;
  }

  function clearPhotoSelection() {
    if (!photoInput) return;
    photoInput.value = "";
    updatePhotoSelection();
  }

  function photoError(file) {
    if (!file) return "";
    if (file.size > 2 * 1024 * 1024) return "2 MiB 이하의 사진을 선택해 주세요.";
    const allowed = ["image/jpeg", "image/png"].includes(file.type);
    return allowed && file.size ? "" : "JPEG 또는 PNG 사진을 선택해 주세요.";
  }

  function updatePhotoSelection() {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    previewUrl = null;
    preview.removeAttribute("src");
    preview.hidden = true;
    const file = photoInput.files[0];
    const error = photoError(file);
    photoFeedback.textContent = error;
    removePhoto.hidden = !file;
    if (file && !error) {
      previewUrl = URL.createObjectURL(file);
      preview.src = previewUrl;
      preview.hidden = false;
    }
  }

  function lockPhotoSelection(locked) {
    if (photoInput) photoInput.disabled = removePhoto.disabled = locked;
  }

  function displayDetail(row) {
    clearAttachment();
    selectedId = row.id;
    detail.replaceChildren(element("h2", row.title), element("p", row.body, "support-text"),
      element("p", "접수: " + row.createdAt + " UTC"));
    if (row.orderId) detail.append(element("p", "관련 주문: " + row.orderId));
    if (row.hasAttachment) detail.append(attachmentControls(row.id));
    detail.append(element("h3", row.status === "ANSWERED" ? "운영자 답변" : "답변 대기"));
    if (row.status === "ANSWERED") {
      detail.append(element("p", row.replyBody, "support-text"), element("p", "답변: " + row.repliedAt + " UTC"));
    }
    const round = row.followUp;
    if (round) {
      detail.append(element("h3", "추가 질문"), element("p", round.question, "support-text"),
        element("p", "접수: " + round.askedAt + " UTC"), element("h3", round.repliedAt ? "추가 답변" : "추가 답변 대기"));
      if (round.repliedAt) {
        detail.append(element("p", round.reply, "support-text"), element("p", "답변: " + round.repliedAt + " UTC"));
      }
    }
    detail.hidden = false;
    if (reply) reply.hidden = row.status !== "PENDING";
    if (followUp) followUp.hidden = row.status !== "ANSWERED" || Boolean(round);
    if (followUpReply) followUpReply.hidden = !round || Boolean(round.repliedAt);
  }

  async function loadDetail(id) {
    if (busy) return;
    const request = begin();
    const {signal} = request;
    clearDetail();
    status.textContent = "문의를 불러오는 중입니다.";
    try {
      await assertAccount(signal);
      if (signal.aborted) return;
      const row = await call(endpoint + "/" + id, {signal});
      if (signal.aborted) return;
      await assertAccount(signal);
      if (signal.aborted) return;
      displayDetail(row);
      status.textContent = "";
    } catch (error) {
      if (!signal.aborted) failure(error, "문의 상세를 불러오지 못했습니다.");
    }
  }

  async function loadList(number = 0, preserveDetail = false) {
    if (busy) return false;
    const {signal} = begin();
    if (!preserveDetail) clearDetail();
    status.textContent = "문의 목록을 불러오는 중입니다.";
    previous.disabled = next.disabled = true;
    try {
      await assertAccount(signal);
      const params = new URLSearchParams({page: String(number)});
      if (filter?.value) params.set("status", filter.value);
      const result = await call(endpoint + "?" + params, {signal});
      if (signal.aborted) return false;
      await assertAccount(signal);
      if (signal.aborted) return false;
      pageNumber = result.page;
      list.replaceChildren(...result.items.map(row => {
        const item = element("li", "");
        const button = element("button", row.title);
        button.type = "button";
        button.addEventListener("click", () => loadDetail(row.id));
        const state = {PENDING: "추가 답변 대기", ANSWERED: "추가 답변 완료"}[row.followUpStatus]
          || (row.status === "ANSWERED" ? "답변 완료" : "답변 대기");
        item.append(button, element("span", " · " + state + " · " + row.createdAt + " UTC"));
        return item;
      }));
      previous.disabled = pageNumber === 0;
      next.disabled = !result.hasNext;
      panel.hidden = false;
      login.hidden = true;
      status.textContent = result.items.length ? "" : "조회할 문의가 없습니다.";
      return true;
    } catch (error) {
      if (!signal.aborted) {
        list.replaceChildren();
        failure(error, "문의 목록을 불러오지 못했습니다.");
      }
      return false;
    }
  }

  async function write(form, url, payload, notice, key, photo) {
    if (busy) return;
    const {signal} = begin();
    busy = true;
    const button = form.querySelector('[type="submit"]');
    button.disabled = true;
    if (form === create) lockPhotoSelection(true);
    status.textContent = "저장 중입니다.";
    try {
      await assertAccount(signal);
      const headers = {"X-Checkout-Account": account};
      if (key) headers["Idempotency-Key"] = key;
      let body = JSON.stringify(payload);
      if (photo) {
        const formData = new FormData();
        formData.append("inquiry", new Blob([body], {type: "application/json"}));
        formData.append("photo", photo, "photo");
        body = formData;
      }
      const row = await call(url, {method: "POST", headers, body, signal});
      if (signal.aborted) return;
      await assertAccount(signal);
      if (signal.aborted) return;
      if (row.id !== selectedId) clearDetail();
      submissions.delete(form);
      form.reset();
      if (form === create) {
        clearPhotoSelection();
        lockPhotoSelection(false);
      }
      displayDetail(row);
      busy = button.disabled = false;
      const refreshed = loadList(0, true);
      const refreshRequest = active;
      await refreshed;
      if (active === refreshRequest && !panel.hidden) {
        status.textContent = notice + (status.textContent && list.children.length === 0 ? " " + status.textContent : "");
      }
    } catch (error) {
      if (!signal.aborted) failure(error, "저장 결과를 확인하지 못했습니다. 내용을 확인한 뒤 다시 시도해주세요.");
    } finally {
      if (!signal.aborted) {
        busy = button.disabled = false;
        if (form === create) lockPhotoSelection(false);
      }
    }
  }

  function writeWithKey(form, url, payload, notice, photo = null) {
    if (busy) return;
    const fingerprint = JSON.stringify([url, payload]);
    const saved = submissions.get(form);
    const key = saved?.fingerprint === fingerprint && saved.photo === photo ? saved.key : randomUuid();
    submissions.set(form, {fingerprint, key, photo});
    write(form, url, payload, notice, key, photo);
  }

  if (create) {
    preview?.addEventListener("error", () => {
      if (!previewUrl) return;
      preview.hidden = true;
      photoFeedback.textContent = "사진을 읽을 수 없습니다. 다른 JPEG 또는 PNG 사진을 선택해 주세요.";
    });
    photoInput?.addEventListener("change", updatePhotoSelection);
    removePhoto?.addEventListener("click", () => {
      clearPhotoSelection();
      photoInput.focus();
    });
    const orderButton = create.querySelector("[data-support-orders]");
    const orderStatus = create.querySelector("[data-support-order-status]");
    orderButton.addEventListener("click", async () => {
      if (busy) return;
      const {signal} = begin();
      busy = orderButton.disabled = true;
      try {
        await assertAccount(signal);
        const result = await call("/api/orders?page=" + orderPage, {signal});
        if (signal.aborted) return;
        for (const order of result.orders) {
          create.elements.orderId.append(new Option(order.orderId + " · " + order.productName, order.orderId));
        }
        orderPage++;
        orderButton.hidden = !result.hasNext;
        orderButton.textContent = "주문 더 불러오기";
        orderStatus.textContent = result.orders.length ? "주문 목록을 불러왔습니다." : "연결할 주문이 없습니다.";
      } catch (error) {
        if (!signal.aborted) failure(error, "주문을 불러오지 못했습니다. 다시 시도해주세요.");
      } finally {
        if (!signal.aborted) busy = orderButton.disabled = false;
      }
    });
    create.addEventListener("submit", event => {
      event.preventDefault();
      if (busy) return;
      const photo = photoInput?.files[0] ?? null;
      const error = photoError(photo) || (photo && photoFeedback.textContent);
      if (error) {
        photoFeedback.textContent = error;
        photoInput.focus();
        return;
      }
      const fields = create.elements;
      const payload = {title: fields.title.value.trim(), body: fields.body.value.trim(), orderId: fields.orderId.value || null};
      writeWithKey(create, endpoint, payload, "문의가 접수됐습니다.", photo);
    });
  }
  if (reply) {
    reply.addEventListener("submit", event => {
      event.preventDefault();
      if (selectedId && !reply.hidden) {
        write(reply, endpoint + "/" + selectedId + "/reply", {body: reply.elements.body.value.trim()}, "답변을 저장했습니다.");
      }
    });
  }
  for (const [form, path, notice] of [
    [followUp, "/follow-up", "추가 질문이 접수됐습니다."],
    [followUpReply, "/follow-up/reply", "추가 답변을 저장했습니다."],
  ]) {
    form?.addEventListener("submit", event => {
      event.preventDefault();
      if (selectedId && !form.hidden) {
        writeWithKey(form, endpoint + "/" + selectedId + path, {body: form.elements.body.value.trim()}, notice);
      }
    });
  }
  filter?.addEventListener("change", () => loadList());
  previous.addEventListener("click", () => loadList(pageNumber - 1));
  next.addEventListener("click", () => loadList(pageNumber + 1));
  async function openInitial() {
    if (await loadList() && linkedInquiryId) await loadDetail(linkedInquiryId);
  }
  refresh.addEventListener("click", () => selectedId ? loadDetail(selectedId)
    : linkedInquiryId ? openInitial() : loadList(pageNumber));
  window.addEventListener("focus", async () => {
    const observed = account;
    if (!observed) return;
    const request = active;
    try {
      const session = await call("/api/auth/session");
      if (active === request && account === observed && (!session.authenticated || observed !== session.checkoutAccount || admin && !session.admin)) {
        failure({status: 401});
      }
    } catch {
      if (active === request && account === observed) failure({status: 401});
    }
  });
  window.addEventListener("pagehide", clearPrivate);
  window.addEventListener("pageshow", event => { if (event.persisted) openInitial(); });
  openInitial();
})();
