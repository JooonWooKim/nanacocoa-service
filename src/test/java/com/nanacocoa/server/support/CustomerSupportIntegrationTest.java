package com.nanacocoa.server.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.support.dto.reqeust.SupportRequests;
import com.nanacocoa.server.support.dto.response.SupportResponses.Faq;
import com.nanacocoa.server.support.dto.response.SupportResponses.FaqDraftView;
import com.nanacocoa.server.support.dto.response.SupportResponses.Receipt;
import com.nanacocoa.server.support.repository.InquiryAttachmentRepository;
import com.nanacocoa.server.support.repository.InquiryRepository;
import com.nanacocoa.server.support.service.FaqCatalog;
import com.nanacocoa.server.support.service.FaqDraftService;
import com.nanacocoa.server.support.service.SupportService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import static com.nanacocoa.server.CsrfRequests.csrf;
import static com.nanacocoa.server.common.exception.ErrorCode.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=never", "spring.jpa.open-in-view=false", "cart.cleanup.initial-delay=1h",
        "product-image.storage-mode=mock", "toss-payments.enabled=false"})
class CustomerSupportIntegrationTest {
    static final String API = "/api/support/inquiries";
    static final String ADMIN = "/api/admin/support/inquiries";
    static final String FAQ_DRAFT = "/api/admin/support/faq/draft";
    static final String PASSWORD = "SyntheticSupport123!";

    @DynamicPropertySource static void database(DynamicPropertyRegistry values) {
        String mysql = System.getenv("SUPPORT_TEST_DB_URL");
        if (mysql != null && !mysql.startsWith("jdbc:mysql://127.0.0.1:")) {
            throw new IllegalArgumentException("Loopback test database required");
        }
        values.add("spring.datasource.url", () -> mysql == null
                ? "jdbc:h2:mem:support;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000" : mysql);
        values.add("spring.datasource.driver-class-name", () -> mysql == null ? "org.h2.Driver" : "com.mysql.cj.jdbc.Driver");
        values.add("spring.datasource.username", () -> mysql == null ? "sa" : "root");
        values.add("spring.datasource.password", () -> "");
    }

    @Autowired SupportService service;
    @Autowired FaqDraftService faqDrafts;
    @Autowired InquiryRepository inquiries;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean InquiryAttachmentRepository attachments;
    @Autowired MemberRepository members;
    @Autowired PasswordEncoder passwords;
    @Autowired JdbcTemplate sql;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    Member owner, stranger, admin;

    @BeforeEach void fixture() {
        owner = member(false);
        stranger = member(false);
        admin = member(true);
    }

    Member member(boolean admin) {
        var member = Member.builder().email(UUID.randomUUID()+"@example.test").name("합성 회원")
                .password(passwords.encode(PASSWORD)).build();
        member.setAdmin(admin);
        return members.saveAndFlush(member);
    }
    UserDetailsImpl user(Member m) { return new UserDetailsImpl(m.getId(), m.getEmail(), m.getAuthenticationGeneration()); }
    String key() { return UUID.randomUUID().toString(); }
    MockHttpSession login(Member m) throws Exception {
        return (MockHttpSession)mvc.perform(post("/api/auth/login").with(csrf(mvc))
                .contentType("application/json").content(json.writeValueAsString(Map.of("email", m.getEmail(), "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }
    String order(Member member) {
        String number = "NC_" + key().replace("-", "");
        sql.update("insert into orders (order_id,member_id,total_amount,status,version,created_at,updated_at) values (?,?,42000,'CREATED',0,current_timestamp,current_timestamp)",
                number, member.getId());
        return number;
    }

    @Test void publicFaqUsesPolicyLinkAndCatalogDistinguishesEmptyFromInvalid() throws Exception {
        mvc.perform(get("/api/support/faq")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[2].policyHref").value("policies.html?document=SHIPPING_RETURN"));
        var empty = new FaqCatalog(json, new ByteArrayResource("[]".getBytes(StandardCharsets.UTF_8)));
        assertThat(empty.entries()).isEmpty();
        var invalid = new FaqCatalog(json, new ByteArrayResource("{".getBytes(StandardCharsets.UTF_8)));
        assertThatThrownBy(invalid::entries).isInstanceOfSatisfying(NanacocoaException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FAQ_UNAVAILABLE));
    }

    @Test void memberContactValidatesOrderOwnerAndInputWithoutChangingOrder() throws Exception {
        String own = order(owner), foreign = order(stranger);
        var session = login(owner);
        long count = inquiries.count();
        for (String rejected : List.of(foreign, "missing", own.toLowerCase(Locale.ROOT))) {
            mvc.perform(post(API).session(session).with(csrf(mvc)).header("Idempotency-Key", key())
                    .contentType("application/json").content(json.writeValueAsString(new SupportRequests.Create("제목","본문",rejected))))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_01"));
        }
        mvc.perform(post(API).session(session).with(csrf(mvc)).header("Idempotency-Key", key())
                .contentType("application/json").content(json.writeValueAsString(new SupportRequests.Create(" ", "본문", null))))
                .andExpect(status().isBadRequest());
        assertThat(inquiries.count()).isEqualTo(count);
        mvc.perform(post(API).session(session).with(csrf(mvc)).header("Idempotency-Key", key())
                .contentType("application/json").content(json.writeValueAsString(new SupportRequests.Create(" 질문 ", "첫 줄\n둘째 줄", own))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.orderId").value(own))
                .andExpect(jsonPath("$.data.body").value("첫 줄\n둘째 줄"))
                .andExpect(header().string("Cache-Control", "no-store"));
        assertThat(sql.queryForObject("select status from orders where order_id=?", String.class, own)).isEqualTo("CREATED");
    }

    @Test void concurrentSameKeyReturnsOneInquiryAndChangedPayloadConflicts() throws Exception {
        String id = key();
        var payload = new SupportRequests.Create(" 회신 ", "내용", null);
        var workers = Executors.newFixedThreadPool(2);
        try {
            Callable<com.nanacocoa.server.support.dto.response.SupportResponses.Receipt> job =
                    () -> service.create(payload, id, null, user(owner));
            var results = workers.invokeAll(List.of(job, job));
            var first = results.get(0).get();
            var second = results.get(1).get();
            assertThat(first.inquiry().id()).isEqualTo(second.inquiry().id());
            assertThat(List.of(first.replayed(), second.replayed())).containsExactlyInAnyOrder(true, false);
            assertThatThrownBy(() -> service.create(new SupportRequests.Create("다른 내용", "본문", null), id, null, user(owner)))
                    .isInstanceOfSatisfying(NanacocoaException.class,e -> assertThat(e.getErrorCode()).isEqualTo(SUPPORT_REQUEST_CONFLICT));
        } finally { workers.shutdownNow(); }
    }

    @Test void ownListPaginatesAndCrossMemberAccessMatchesMissing() throws Exception {
        for (int n = 0; n < 21; n++) service.create(new SupportRequests.Create("문의 " + n, "본문", null), key(), null, user(owner));
        var detail = service.own("0", user(owner));
        assertThat(detail.items()).hasSize(20);
        assertThat(detail.hasNext()).isTrue();
        assertThat(service.own("1", user(owner)).items()).hasSize(1);
        var other = login(stranger);
        for (String id : List.of(detail.items().get(0).id().toString(), "9223372036854775807")) {
            mvc.perform(get(API + "/" + id).session(other)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("SUPPORT_02"));
        }
        mvc.perform(get(API).session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test void writesRequireSessionCsrfAndMatchingAccount() throws Exception {
        var session = login(owner);
        String payload = json.writeValueAsString(new SupportRequests.Create("제목", "본문", null));
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
        mvc.perform(post(API).session(session).header("Idempotency-Key",key()).contentType("application/json").content(payload))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post(API).session(session).with(csrf(mvc)).header("Idempotency-Key",key())
                .header("X-Checkout-Account",stranger.checkoutAccount()).contentType("application/json").content(payload))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SUPPORT_05"));
        session.invalidate();
        mvc.perform(post(API).with(csrf(mvc)).header("Idempotency-Key",key()).contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized());
        assertThat(service.own("0", user(owner)).items()).isEmpty();
    }

    @Test void operatorsCanAnswerOnlyOnceAndOwnerSeesConfirmedReply() throws Exception {
        var open = service.create(new SupportRequests.Create("질문", "본문", null), key(), null, user(owner)).inquiry();
        String id = open.id().toString();
        transactions.executeWithoutResult(status -> {
            service.reply(id, new SupportRequests.Reply("롤백될 답변"), null, user(admin));
            inquiries.flush();
            status.setRollbackOnly();
        });
        assertThat(service.ownDetail(id,user(owner)).replyBody()).isNull();
        assertThat(service.ownDetail(id,user(owner)).status().name()).isEqualTo("PENDING");
        var session = login(owner);
        mvc.perform(get(ADMIN).session(session)).andExpect(status().isForbidden());
        mvc.perform(post(ADMIN+"/"+id+"/reply").session(session).with(csrf(mvc)).contentType("application/json")
                .content("{\"body\":\"권한 없는 답변\"}")).andExpect(status().isForbidden());
        assertThat(service.adminList("PENDING","0",user(admin)).items()).anyMatch(row -> row.id().equals(open.id()));
        var workers=Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> reply=()->{
                try { service.reply(id,new SupportRequests.Reply("확정 답변"),null,user(admin));return true; }
                catch(NanacocoaException e){assertThat(e.getErrorCode()).isEqualTo(SUPPORT_REPLY_CONFLICT);return false;}
            };
            var results=workers.invokeAll(List.of(reply,reply));
            assertThat(List.of(results.get(0).get(),results.get(1).get())).containsExactlyInAnyOrder(true,false);
        } finally { workers.shutdownNow(); }
        mvc.perform(get(API + "/" + id).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ANSWERED")).andExpect(jsonPath("$.data.replyBody").value("확정 답변"))
                .andExpect(jsonPath("$.data.repliedBy").doesNotExist());
        assertThat(service.adminList("ANSWERED","0",user(admin)).items()).anyMatch(row -> row.id().equals(open.id()));
    }

    @Test void followUpEndpointsPreserveOriginalAnswerAndEnforceOwnerStateAndCsrf() throws Exception {
        var original = service.create(new SupportRequests.Create("문의", "첫 질문", null), key(), null, user(owner)).inquiry();
        String id = original.id().toString();
        String followUp = API + "/" + id + "/follow-up";
        String answer = ADMIN + "/" + id + "/follow-up/reply";
        var buyer = login(owner);
        var other = login(stranger);
        var operator = login(admin);
        String questionKey = key();
        String replyKey = key();
        String question = "{\"body\":\" 추가 질문 \"}";
        String response = "{\"body\":\"추가 답변\"}";

        mvc.perform(post(followUp).with(csrf(mvc)).header("Idempotency-Key", questionKey)
                .contentType("application/json").content(question)).andExpect(status().isUnauthorized());
        mvc.perform(post(followUp).session(buyer).header("Idempotency-Key", questionKey)
                .contentType("application/json").content(question)).andExpect(status().isForbidden());
        for (String target : List.of(followUp, API + "/9223372036854775807/follow-up")) {
            mvc.perform(post(target).session(other).with(csrf(mvc)).header("Idempotency-Key", questionKey)
                    .contentType("application/json").content(question))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SUPPORT_02"));
        }
        mvc.perform(post(followUp).session(buyer).with(csrf(mvc)).header("Idempotency-Key", questionKey)
                .contentType("application/json").content(question))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SUPPORT_06"));
        service.reply(id, new SupportRequests.Reply("최초 답변"), null, user(admin));
        mvc.perform(post(answer).session(operator).with(csrf(mvc)).header("Idempotency-Key", replyKey)
                .contentType("application/json").content(response)).andExpect(status().isConflict());
        mvc.perform(post(followUp).session(buyer).with(csrf(mvc)).header("Idempotency-Key", questionKey)
                .header("X-Checkout-Account", stranger.checkoutAccount()).contentType("application/json").content(question))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SUPPORT_05"));
        mvc.perform(post(followUp).session(buyer).with(csrf(mvc)).contentType("application/json").content(question))
                .andExpect(status().isBadRequest());
        mvc.perform(post(followUp).session(buyer).with(csrf(mvc)).header("Idempotency-Key", questionKey)
                .contentType("application/json").content(question)).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.followUp.question").value("추가 질문"));
        mvc.perform(get(ADMIN).session(operator).param("status", "FOLLOW_UP_PENDING"))
                .andExpect(jsonPath("$.data.items[?(@.id == " + id + ")].followUpStatus").value("PENDING"));
        mvc.perform(post(answer).session(buyer).with(csrf(mvc)).header("Idempotency-Key", replyKey)
                .contentType("application/json").content(response)).andExpect(status().isForbidden());
        mvc.perform(post(answer).session(operator).with(csrf(mvc)).header("Idempotency-Key", replyKey)
                .contentType("application/json").content(response)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.followUp.reply").value("추가 답변"));
        mvc.perform(post(followUp).session(buyer).with(csrf(mvc)).header("Idempotency-Key", questionKey)
                .contentType("application/json").content(question)).andExpect(status().isOk());
        mvc.perform(post(answer).session(operator).with(csrf(mvc)).header("Idempotency-Key", replyKey)
                .contentType("application/json").content(response)).andExpect(status().isOk());
        mvc.perform(get(ADMIN).session(operator).param("status", "FOLLOW_UP_PENDING"))
                .andExpect(jsonPath("$.data.items[?(@.id == " + id + ")]").isEmpty());
        mvc.perform(get(API + "/" + id).session(buyer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ANSWERED"))
                .andExpect(jsonPath("$.data.replyBody").value("최초 답변"))
                .andExpect(jsonPath("$.data.followUp.reply").value("추가 답변"))
                .andExpect(jsonPath("$.data.followUp.repliedBy").doesNotExist());
    }

    @Test void concurrentFollowUpWritesReplayOnceAndRolledBackReplyCanBeRetried() throws Exception {
        String id = service.create(new SupportRequests.Create("문의", "본문", null), key(), null, user(owner))
                .inquiry().id().toString();
        service.reply(id, new SupportRequests.Reply("최초 답변"), null, user(admin));
        String questionKey = key();
        String replyKey = key();
        var question = new SupportRequests.Reply("추가 질문");
        var answer = new SupportRequests.Reply("추가 답변");
        Callable<Receipt> ask = () -> service.askFollowUp(id, question, questionKey, null, user(owner));
        Callable<Receipt> reply = () -> service.replyToFollowUp(id, answer, replyKey, null, user(admin));
        var workers = Executors.newFixedThreadPool(2);
        try {
            var questions = workers.invokeAll(List.of(ask, ask), 15, TimeUnit.SECONDS);
            assertThat(List.of(questions.get(0).get().replayed(), questions.get(1).get().replayed()))
                    .containsExactlyInAnyOrder(true, false);
            assertThatThrownBy(() -> service.askFollowUp(id, new SupportRequests.Reply("바뀐 질문"), questionKey, null, user(owner)))
                    .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SUPPORT_FOLLOW_UP_CONFLICT));

            transactions.executeWithoutResult(tx -> {
                service.replyToFollowUp(id, answer, replyKey, null, user(admin));
                inquiries.flush();
                tx.setRollbackOnly();
            });
            assertThat(service.ownDetail(id, user(owner)).followUp().reply()).isNull();
            var replies = workers.invokeAll(List.of(reply, reply), 15, TimeUnit.SECONDS);
            assertThat(List.of(replies.get(0).get().replayed(), replies.get(1).get().replayed()))
                    .containsExactlyInAnyOrder(true, false);
            assertThatThrownBy(() -> service.replyToFollowUp(id, answer, key(), null, user(admin)))
                    .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SUPPORT_FOLLOW_UP_CONFLICT));
            var detail = service.ownDetail(id, user(owner));
            assertThat(detail.followUp().reply()).isEqualTo("추가 답변");
            assertThat(detail.followUp().repliedAt()).isEqualTo(replies.get(0).get().inquiry().followUp().repliedAt());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test void faqDraftRequiresAdminAndCsrfAndExportsWithoutChangingPublicFaq() throws Exception {
        FaqDraftView initial = resetFaqDraft();
        var editor = login(admin);
        var customer = login(owner);
        var draft = new ArrayList<>(initial.items());
        draft.add(0, new Faq("fixture-order", "초안 문답", "<strong>일반 텍스트</strong>", null));
        String payload = json.writeValueAsString(new SupportRequests.SaveFaqDraft(initial.revision(), initial.catalogRevision(), draft));
        String publicBefore = mvc.perform(get("/api/support/faq")).andReturn().getResponse().getContentAsString();
        mvc.perform(get(FAQ_DRAFT)).andExpect(status().isUnauthorized());
        mvc.perform(get(FAQ_DRAFT).session(customer)).andExpect(status().isForbidden());
        mvc.perform(get(FAQ_DRAFT + "/export?revision=0").session(customer)).andExpect(status().isForbidden());
        mvc.perform(put(FAQ_DRAFT).session(customer).with(csrf(mvc)).contentType("application/json").content(payload))
                .andExpect(status().isForbidden());
        mvc.perform(put(FAQ_DRAFT).session(editor).contentType("application/json").content(payload))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(put(FAQ_DRAFT).session(editor).with(csrf(mvc)).header("X-Checkout-Account", owner.checkoutAccount())
                .contentType("application/json").content(payload)).andExpect(status().isConflict());
        mvc.perform(put(FAQ_DRAFT).session(editor).with(csrf(mvc)).contentType("application/json").content(payload))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.items[0].id").value("fixture-order"));
        mvc.perform(get(FAQ_DRAFT).session(login(admin)))
                .andExpect(jsonPath("$.data.items[0].answer").value("<strong>일반 텍스트</strong>"));
        var file = mvc.perform(get(FAQ_DRAFT + "/export?revision=1").session(editor))
                .andExpect(status().isOk()).andExpect(content().contentType("application/json"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"faq.json\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new FaqCatalog(json, new ByteArrayResource(file)).entries()).containsExactlyElementsOf(draft);
        assertThat(mvc.perform(get("/api/support/faq")).andReturn().getResponse().getContentAsString()).isEqualTo(publicBefore);
    }

    @Test void faqDraftValidatesExistingLinksAndKeepsOneConcurrentWriter() throws Exception {
        var initial = resetFaqDraft();
        var user = user(admin);
        var original = initial.items().get(0);
        var withoutOriginal = initial.items().subList(1, initial.items().size());
        assertThatThrownBy(() -> faqDrafts.save(new SupportRequests.SaveFaqDraft(0L, initial.catalogRevision(), withoutOriginal), null, user))
                .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FAQ_DRAFT_INVALID));
        for (Faq bad : List.of(original, new Faq("fixture-bad", " ", "답변", null),
                new Faq("fixture-link", "질문", "답변", "https://example.test"))) {
            var items = new ArrayList<>(initial.items());
            items.add(bad);
            assertThatThrownBy(() -> faqDrafts.save(new SupportRequests.SaveFaqDraft(0L, initial.catalogRevision(), items), null, user))
                    .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FAQ_DRAFT_INVALID));
        }
        var withoutPolicy = initial.items().stream().map(row -> new Faq(row.id(), row.question(), row.answer(), null)).toList();
        assertThatThrownBy(() -> faqDrafts.save(new SupportRequests.SaveFaqDraft(0L, initial.catalogRevision(), withoutPolicy), null, user))
                .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FAQ_DRAFT_INVALID));

        var pool = Executors.newFixedThreadPool(2);
        try {
            var requests = List.of("첫 번째 편집", "두 번째 편집").stream().<Callable<Boolean>>map(question -> () -> {
                var items = new ArrayList<>(initial.items());
                items.set(0, new Faq(original.id(), question, original.answer(), original.policyHref()));
                try {
                    faqDrafts.save(new SupportRequests.SaveFaqDraft(0L, initial.catalogRevision(), items), null, user);
                    return true;
                } catch (NanacocoaException failure) {
                    assertThat(failure.getErrorCode()).isEqualTo(FAQ_DRAFT_CONFLICT);
                    return false;
                }
            }).toList();
            var results = pool.invokeAll(requests, 15, TimeUnit.SECONDS);
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(true, false);
            assertThat(faqDrafts.get(user).revision()).isEqualTo(1);
            assertThat(faqDrafts.get(user).items().get(0).question()).isIn("첫 번째 편집", "두 번째 편집");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void faqDraftWithOldCatalogRemainsReadableAndRequiresReloadBeforeExport() {
        var initial = resetFaqDraft();
        var user = user(admin);
        var draft = new ArrayList<>(initial.items());
        draft.add(new Faq("fixture-old", "이전 초안", "보존할 답변", null));
        var saved = faqDrafts.save(new SupportRequests.SaveFaqDraft(0L, initial.catalogRevision(), draft), null, user);
        String oldRevision = "a".repeat(64);
        sql.update("update support_faq_draft set catalog_revision = ? where id = 1", oldRevision);
        var stale = faqDrafts.get(user);
        assertThat(stale.draftCatalogRevision()).isEqualTo(oldRevision);
        assertThat(stale.items()).containsExactlyElementsOf(draft);
        assertThatThrownBy(() -> faqDrafts.export(saved.revision(), user))
                .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FAQ_DRAFT_CONFLICT));
        assertThatThrownBy(() -> faqDrafts.save(new SupportRequests.SaveFaqDraft(saved.revision(), oldRevision, draft), null, user))
                .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FAQ_DRAFT_CONFLICT));
        var reloaded = faqDrafts.save(new SupportRequests.SaveFaqDraft(saved.revision(), stale.catalogRevision(), stale.published()), null, user);
        assertThat(reloaded.draftCatalogRevision()).isEqualTo(stale.catalogRevision());
        sql.update("update support_faq_draft set catalog_revision = ? where id = 1", oldRevision);
        assertThat(faqDrafts.get(user).draftCatalogRevision()).isEqualTo(stale.catalogRevision());
    }

    private FaqDraftView resetFaqDraft() {
        sql.update("update support_faq_draft set revision = 0, catalog_revision = null, items_json = null where id = 1");
        return faqDrafts.get(user(admin));
    }

    @Test void jpegOrientationIsAppliedToStoredPixelsBeforeRemovingExif() throws Exception {
        var session = login(owner);
        var input = inquiryPart(new SupportRequests.Create("방향 확인", "사진", null));
        // Quadrants A, B, C, D in reading order. Sample centers to avoid JPEG edge artifacts.
        String[] expected = {"ABCD", "BADC", "DCBA", "CDAB", "ACBD", "CADB", "DBCA", "BDAC"};
        for (int orientation = 1; orientation <= 8; orientation++) {
            byte[] source = orientedJpeg(orientation);
            var file = new MockMultipartFile("photo", "fixture.jpg", "image/jpeg", source);
            var result = mvc.perform(multipart(API).file(input).file(file).session(session).with(csrf(mvc))
                            .header("Idempotency-Key", key()))
                    .andExpect(status().isCreated()).andReturn();
            long id = json.readTree(result.getResponse().getContentAsByteArray()).at("/data/id").asLong();
            byte[] stored = mvc.perform(get(API + "/" + id + "/attachment").session(session))
                    .andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"))
                    .andReturn().getResponse().getContentAsByteArray();
            assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
            var image = ImageIO.read(new ByteArrayInputStream(stored));
            assertThat(image.getWidth()).isEqualTo(orientation >= 5 ? 32 : 64);
            assertThat(image.getHeight()).isEqualTo(orientation >= 5 ? 64 : 32);
            for (int corner = 0; corner < 4; corner++) {
                int x = image.getWidth() * (1 + 2 * (corner % 2)) / 4;
                int y = image.getHeight() * (1 + 2 * (corner / 2)) / 4;
                int shade = expected[orientation - 1].charAt(corner) - 'A';
                assertThat(image.getRGB(x, y) & 255).as("orientation %s, corner %s", orientation, corner)
                        .isBetween(shade * 64 + 24, shade * 64 + 40);
            }
        }
    }

    private static byte[] orientedJpeg(int orientation) throws IOException {
        var image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 64; x++) {
                int gray = 32 + 64 * (x / 32 + 2 * (y / 16));
                image.setRGB(x, y, gray * 0x010101);
            }
        }
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        byte[] jpeg = output.toByteArray();
        // Insert APP1 after JFIF. Alternate TIFF byte order and put a different tag first.
        int offset = 4 + Short.toUnsignedInt(ByteBuffer.wrap(jpeg).getShort(4));
        boolean little = orientation % 2 == 0;
        var result = ByteBuffer.allocate(jpeg.length + 48);
        result.put(jpeg, 0, offset).putShort((short) 0xffe1).putShort((short) 46);
        result.put("Exif".getBytes(StandardCharsets.US_ASCII)).putShort((short) 0);
        result.order(little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        result.putShort((short) (little ? 0x4949 : 0x4d4d)).putShort((short) 42).putInt(8).putShort((short) 2);
        result.putShort((short) 0x0100).putShort((short) 4).putInt(1).putInt(64);
        result.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation);
        result.putShort((short) 0).putInt(0);
        return result.put(jpeg, offset, jpeg.length - offset).array();
    }

    @Test void attachedPhotoIsPrivateAndSameFileReplaysWithoutExposingBytesInLists() throws Exception {
        var session = login(owner);
        var usurper = login(stranger);
        var operator = login(admin);
        String requestKey = key();
        String number = order(owner);
        var input = new SupportRequests.Create("파손 문의", "사진을 확인해 주세요.", number);
        byte[] png = image("png", 4, 3, 0x112233);
        byte[] original = Arrays.copyOf(png, 2 * 1024 * 1024);
        Arrays.fill(original, png.length, original.length, (byte) 97);
        var file = new MockMultipartFile("photo", "fixture.png", "image/png", original);
        var created = mvc.perform(multipart(API).file(inquiryPart(input)).file(file).session(session).with(csrf(mvc))
                        .header("Idempotency-Key", requestKey)
                        .header("X-Checkout-Account", members.findById(owner.getId()).orElseThrow().checkoutAccount()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.hasAttachment").value(true))
                .andExpect(jsonPath("$.data.orderId").value(number)).andReturn();
        String id = json.readTree(created.getResponse().getContentAsByteArray()).at("/data/id").asText();
        assertThat(sql.queryForObject("select status from orders where order_id=?", String.class, number)).isEqualTo("CREATED");
        mvc.perform(multipart(API).file(inquiryPart(input)).file(file).session(session).with(csrf(mvc))
                        .header("Idempotency-Key", requestKey))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(Long.valueOf(id)));
        var changed = new MockMultipartFile("photo", "fixture.png", "image/png", image("png", 4, 3, 0x654321));
        mvc.perform(multipart(API).file(inquiryPart(input)).file(changed).session(session).with(csrf(mvc))
                .header("Idempotency-Key", requestKey)).andExpect(status().isConflict());
        mvc.perform(post(API).session(session).with(csrf(mvc)).header("Idempotency-Key", requestKey)
                .contentType("application/json").content(json.writeValueAsBytes(input))).andExpect(status().isConflict());
        mvc.perform(get(API).session(session)).andExpect(jsonPath("$.data.items[0].hasAttachment").doesNotExist());

        String path = "/" + id + "/attachment";
        byte[] photo = mvc.perform(get(API + path).session(session)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png")).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(photo).isNotEqualTo(original).hasSizeLessThan(original.length);
        assertThat(ImageIO.read(new ByteArrayInputStream(photo)).getRGB(0, 0) & 0xFFFFFF).isEqualTo(0x112233);
        mvc.perform(get(ADMIN + "/" + id).session(operator)).andExpect(jsonPath("$.data.hasAttachment").value(true));
        mvc.perform(get(ADMIN + path).session(operator)).andExpect(content().bytes(photo));
        var reply = new SupportRequests.Reply("확인했습니다");
        assertThat(service.reply(id, reply, null, user(admin)).hasAttachment()).isTrue();
        assertThat(service.askFollowUp(id, reply, key(), null, user(owner)).inquiry().hasAttachment()).isTrue();
        assertThat(service.replyToFollowUp(id, reply, key(), null, user(admin)).inquiry().hasAttachment()).isTrue();
        mvc.perform(get(API + path).session(session)).andExpect(content().bytes(photo));
        mvc.perform(get(ADMIN + path).session(session)).andExpect(status().isForbidden());
        mvc.perform(get(API + path)).andExpect(status().isUnauthorized());
        String plain = service.create(new SupportRequests.Create("일반 문의", "본문", null), key(), null, user(owner))
                .inquiry().id().toString();
        byte[] hidden = mvc.perform(get(API + path).session(usurper)).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsByteArray();
        mvc.perform(get(API + "/9223372036854775807/attachment").session(session))
                .andExpect(status().isNotFound()).andExpect(content().bytes(hidden));
        mvc.perform(get(API + "/" + plain + "/attachment").session(session))
                .andExpect(status().isNotFound()).andExpect(content().bytes(hidden));
    }

    @Test void invalidAndOversizedPhotosNeverCreateInquiryAndMultipartRequiresCsrf() throws Exception {
        var input = inquiryPart(new SupportRequests.Create("합성 문의", "본문", null));
        var session = login(owner);
        long count = inquiries.count();
        var valid = new MockMultipartFile("photo", "fixture.jpg", "image/jpeg", image("jpeg", 8, 5, 0x1155AA));
        mvc.perform(multipart(API).file(input).file(valid).session(session).header("Idempotency-Key", key()))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(API).file(input).file(valid).file(valid).session(session).with(csrf(mvc))
                        .header("Idempotency-Key", key())).andExpect(status().isBadRequest());
        mvc.perform(multipart(API).file(input).session(session).with(csrf(mvc)).header("Idempotency-Key", key()))
                .andExpect(status().isBadRequest());
        for (byte[] invalid : List.of(new byte[0], "fake jpeg".getBytes(StandardCharsets.UTF_8),
                image("gif", 2, 2, 0x111111), image("png", 4097, 1, 0x123456))) {
            var part = new MockMultipartFile("photo", "fixture.jpg", "image/jpeg", invalid);
            mvc.perform(multipart(API).file(input).file(part).session(session).with(csrf(mvc))
                            .header("Idempotency-Key", key())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("SUPPORT_09"));
        }
        for (String type : List.of("image/png", "image/gif", "application/octet-stream")) {
            var fake = new MockMultipartFile("photo", "fake.png", type, valid.getBytes());
            mvc.perform(multipart(API).file(input).file(fake).session(session).with(csrf(mvc))
                    .header("Idempotency-Key", key())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("SUPPORT_09"));
        }
        var extra = new MockMultipartFile("extra", "extra.jpg", "image/jpeg", valid.getBytes());
        mvc.perform(multipart(API).file(input).file(valid).file(extra).session(session).with(csrf(mvc))
                .header("Idempotency-Key", key())).andExpect(status().isBadRequest());
        var large = new MockMultipartFile("photo", "fixture.jpg", "image/jpeg", new byte[2 * 1024 * 1024 + 1]);
        mvc.perform(multipart(API).file(input).file(large).session(session).with(csrf(mvc))
                        .header("Idempotency-Key", key())).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("SUPPORT_10"));
        assertThat(inquiries.count()).isEqualTo(count);
    }

    @Test void failedAttachmentInsertRollsBackInquiry() throws Exception {
        String requestKey = key();
        long before = attachments.count();
        var file = new MockMultipartFile("photo", "fixture.png", "image/png", image("png", 4, 3, 0x112233));
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataAccessResourceFailureException("fixture"))
                .when(attachments).save(org.mockito.ArgumentMatchers.any());
        assertThatThrownBy(() -> service.createWithAttachment(new SupportRequests.Create("제목", "본문", null),
                List.of(file), requestKey, null, user(owner)))
                .isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
        assertThat(inquiries.findByMemberIdAndRequestKey(owner.getId(), requestKey)).isEmpty();
        assertThat(attachments.count()).isEqualTo(before);
    }

    @Test void photoAndInquiryRollBackTogetherAndConcurrentRetriesKeepOneAttachment() throws Exception {
        String requestKey = key();
        var input = new SupportRequests.Create("합성 문의", "본문", null);
        var file = new MockMultipartFile("photo", "fixture.jpg", "image/jpeg", image("jpeg", 8, 5, 0x1155AA));
        Long rolledBackId = transactions.execute(tx -> {
            var result = service.createWithAttachment(input, List.of(file), requestKey, null, user(owner));
            attachments.flush();
            assertThat(attachments.existsById(result.inquiry().id())).isTrue();
            tx.setRollbackOnly();
            return result.inquiry().id();
        });
        assertThat(attachments.existsById(rolledBackId)).isFalse();
        assertThat(inquiries.findByMemberIdAndRequestKey(owner.getId(), requestKey)).isEmpty();

        var workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Receipt> submit = () -> service.createWithAttachment(input, List.of(file), requestKey, null, user(owner));
            var results = workers.invokeAll(List.of(submit, submit), 15, TimeUnit.SECONDS);
            var first = results.get(0).get();
            var second = results.get(1).get();
            assertThat(List.of(first.replayed(), second.replayed())).containsExactlyInAnyOrder(false, true);
            assertThat(first.inquiry().id()).isEqualTo(second.inquiry().id());
            assertThat(sql.queryForObject("select count(*) from support_inquiry_attachments where inquiry_id=?",
                    Long.class, first.inquiry().id())).isEqualTo(1);
            var photo = service.ownAttachment(first.inquiry().id().toString(), user(owner));
            assertThat(photo.mediaType()).isEqualTo("image/jpeg");
            assertThat(ImageIO.read(new ByteArrayInputStream(photo.content())).getWidth()).isEqualTo(8);
        } finally {
            workers.shutdownNow();
        }
    }

    private MockMultipartFile inquiryPart(SupportRequests.Create input) throws IOException {
        return new MockMultipartFile("inquiry", "", "application/json", json.writeValueAsBytes(input));
    }

    private static byte[] image(String format, int width, int height, int rgb) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, rgb);
        var output = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, output)).isTrue();
        return output.toByteArray();
    }
}
