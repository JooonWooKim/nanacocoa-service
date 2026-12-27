package com.nanacocoa.server.order.inventory;

import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.order.config.CheckoutIntakeProperties;
import com.nanacocoa.server.order.config.CheckoutShippingProperties;
import com.nanacocoa.server.order.dto.reqeust.*;
import com.nanacocoa.server.order.dto.response.OrderResponse;
import com.nanacocoa.server.order.entity.*;
import com.nanacocoa.server.order.entity.ShipmentEvent.Action;
import com.nanacocoa.server.order.repository.OrderRepository;
import com.nanacocoa.server.order.service.*;
import com.nanacocoa.server.payment.dto.reqeust.ConfirmPaymentRequest;
import com.nanacocoa.server.payment.entity.PaymentRecoveryAction;
import com.nanacocoa.server.payment.entity.PaymentStatus;
import com.nanacocoa.server.payment.pg.TossPaymentResponse;
import com.nanacocoa.server.payment.pg.TossPaymentsClient;
import com.nanacocoa.server.payment.service.PaymentRecoveryService;
import com.nanacocoa.server.payment.service.PaymentTransactionalService;
import com.nanacocoa.server.products.dto.reqeust.UpdateInventoryRequest;
import com.nanacocoa.server.products.dto.response.InventoryResponse;
import com.nanacocoa.server.products.entity.Products;
import com.nanacocoa.server.products.entity.SaleStatus;
import com.nanacocoa.server.products.repository.ProductsRepository;
import com.nanacocoa.server.products.service.ProductsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.nanacocoa.server.CsrfRequests.csrf;
import static com.nanacocoa.server.common.exception.ErrorCode.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.http.MediaType;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 같은 테스트를 임시 MySQL과 H2에서 실행합니다. 외부 PG는 호출하지 않습니다. */
@ActiveProfiles("test")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate", "spring.jpa.open-in-view=false",
    "spring.flyway.enabled=true", "spring.sql.init.mode=never",
    "shipping.carriers.test.name=테스트 택배",
    "shipping.carriers.test.tracking-pattern=[0-9]{10}",
    "shipping.carriers.test.tracking-url=https://carrier.example.test/track/{tracking}"
})
class InventoryIntegrationTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String mysql = System.getenv("INVENTORY_TEST_DB_URL");
        registry.add("spring.datasource.url", () -> mysql == null
            ? "jdbc:h2:mem:inventory;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000" : mysql);
        registry.add("spring.datasource.driver-class-name", () -> mysql == null ? "org.h2.Driver" : "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.username", () -> mysql == null ? "sa" : "root");
        registry.add("spring.datasource.password", () -> "");
    }
    @Autowired ProductsRepository products;
    @Autowired OrderRepository orders;
    @Autowired MemberRepository members;
    @Autowired OrderService orderService;
    @Autowired CheckoutShippingProperties checkoutShipping;
    @Autowired CheckoutIntakeProperties checkoutIntake;
    @Autowired ProductsService productsService;
    @Autowired OrderExpirationService expiration;
    @Autowired PaymentTransactionalService payments;
    @Autowired PaymentRecoveryService paymentRecovery;
    @MockitoBean TossPaymentsClient tossPaymentsClient;
    @Autowired JdbcTemplate jdbc;
    @Autowired com.nanacocoa.server.payment.repository.PaymentRepository paymentRepository;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ShippingService shipping;
    @Autowired PasswordEncoder passwordEncoder;
    UserDetailsImpl buyer;
    UserDetailsImpl admin;

    @BeforeEach void setup() { buyer = identity(false); admin = identity(true); }
    UserDetailsImpl identity(boolean administrator) {
        Member member = Member.builder().email(UUID.randomUUID()+"@example.test").name("테스트").password("encoded").build();
        member.setAdmin(administrator);
        member = members.saveAndFlush(member);
        return new UserDetailsImpl(member.getId(), member.getEmail(), member.getAuthenticationGeneration());
    }
    Products product(long quantity) {
        Products product = Products.builder().name("stock-"+UUID.randomUUID()).price(41000L)
            .summary("요약").detailTitle("상세").description("설명").build();
        product.updateInventory(quantity, SaleStatus.ON_SALE, 0);
        return products.saveAndFlush(product);
    }
    OrderResponse order(Products product, int quantity) {
        return submitNewOrder(request(List.of(new OrderItemRequest(product.getId(), quantity))), buyer);
    }
    OrderResponse submitNewOrder(CreateOrderRequest request, UserDetailsImpl owner) {
        return orderService.createOrder(request, UUID.randomUUID().toString(), null, owner).order();
    }
    CreateOrderRequest request(List<OrderItemRequest> items) {
        return new CreateOrderRequest("테스트", "010-0000-0000", "테스트 배송지", null, items);
    }
    void stock(Products product, long available, long reserved) {
        Products actual = products.findById(product.getId()).orElseThrow();
        assertThat(actual.getStockQuantity()).isEqualTo(available);
        assertThat(actual.getReservedQuantity()).isEqualTo(reserved);
    }
    void makeExpired(OrderResponse order) {
        jdbc.update("update orders set reservation_expires_at = ? where order_id = ?", LocalDateTime.now().minusMinutes(1), order.getOrderId());
    }
    PaymentTransactionalService.ApprovalWork approval(OrderResponse order) {
        return payments.prepareApproval(new ConfirmPaymentRequest(UUID.randomUUID().toString(), order.getOrderId(), order.getTotalAmount()),
            UUID.randomUUID().toString(), UUID.randomUUID().toString(), buyer.getUsername());
    }
    TossPaymentResponse response(PaymentTransactionalService.ApprovalWork work, String status) {
        return new TossPaymentResponse(work.paymentKey(), work.orderId(), work.amount(), status, "카드", OffsetDateTime.now(), List.of());
    }

    @Test void persistsTheShippingFeeAndUsesTheOriginalTotalForPaymentAfterAFeeChange() throws Exception {
        long originalFee = checkoutShipping.getFlatFeeWon();
        checkoutShipping.setFlatFeeWon(3_000L);
        try {
            mvc.perform(get("/api/orders/checkout-fee")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/orders/checkout-fee").session(session(buyer)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.shippingFee").value(3_000))
                .andExpect(jsonPath("$.data.freeShippingThresholdWon").value(org.hamcrest.Matchers.nullValue()));
            Products product = product(4);
            var request = new CreateOrderRequest("테스트", "010-0000-0000", "테스트 배송지", null,
                List.of(new OrderItemRequest(product.getId(), 2)), null, 3_000L);
            String key = UUID.randomUUID().toString();
            var initial = orderService.createOrder(request, key, null, buyer).order();
            checkoutShipping.setFlatFeeWon(4_000L);

            var replay = orderService.createOrder(request, key, null, buyer);
            assertThat(replay.created()).isFalse();
            assertThat(replay.order().getOrderId()).isEqualTo(initial.getOrderId());
            assertThat(replay.order().getShippingFee()).isEqualTo(3_000L);
            assertThat(replay.order().getTotalAmount()).isEqualTo(85_000L);
            var detail = orderService.getOrder(initial.getOrderId(), buyer);
            assertThat(detail.shippingFee()).isEqualTo(3_000L);
            assertThat(detail.totalAmount()).isEqualTo(85_000L);
            assertThat(approval(replay.order()).amount()).isEqualTo(85_000L);
            stock(product, 2, 2);
            verifyNoInteractions(tossPaymentsClient);
        } finally {
            checkoutShipping.setFlatFeeWon(originalFee);
        }
    }

    @Test void fullRefundUsesStoredPaidOrFreeShippingAfterThresholdChanges() throws Exception {
        long originalFee = checkoutShipping.getFlatFeeWon();
        Long originalThreshold = checkoutShipping.getFreeShippingThresholdWon();
        try {
            checkoutShipping.setFlatFeeWon(3000);
            for (int quantity : new int[]{2, 3}) {
                checkoutShipping.setFreeShippingThresholdWon(100_000L);
                mvc.perform(get("/api/orders/checkout-fee").session(session(buyer)))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.data.shippingFee").value(3000))
                    .andExpect(jsonPath("$.data.freeShippingThresholdWon").value(100000));
                long fee = quantity == 2 ? 3000 : 0;
                var order = submitNewOrder(new CreateOrderRequest("테스트", "010-0000-0000", "테스트 배송지", null,
                    List.of(new OrderItemRequest(product(4).getId(), quantity)), null, fee), buyer);
                checkoutShipping.setFreeShippingThresholdWon(quantity == 2 ? 1L : null);
                var work = approval(order);
                assertThat(work.amount()).isEqualTo(41_000L * quantity + fee);
                payments.completeApproval(work.paymentId(), response(work, "DONE"));
                var refund = payments.prepareCancellation(work.paymentId(), "전체 취소", UUID.randomUUID().toString(),
                    UUID.randomUUID().toString(), buyer.getUsername());
                assertThat(refund.amount()).isEqualTo(work.amount());
                payments.completeCancellation(refund.cancellationId(), response(work, "CANCELED"));
                assertThat(orderService.getOrder(order.getOrderId(), buyer).shippingFee()).isEqualTo(fee);
            }
        } finally {
            checkoutShipping.setFlatFeeWon(originalFee);
            checkoutShipping.setFreeShippingThresholdWon(originalThreshold);
        }
    }

    @Test void exposesOnlyOrderIntakeStatusToAnonymousBuyers() throws Exception {
        mvc.perform(get("/api/orders/intake-status"))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.acceptingNewOrders").value(true))
            .andExpect(jsonPath("$.data.length()").value(1));
        checkoutIntake.setAcceptingNewOrders(false);
        try {
            mvc.perform(get("/api/orders/intake-status"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.acceptingNewOrders").value(false))
                .andExpect(jsonPath("$.data.length()").value(1));
            mvc.perform(post("/api/orders/intake-status").with(csrf(mvc))).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/orders/checkout-fee")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/orders/submission")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/orders/NC_0000")).andExpect(status().isUnauthorized());
        } finally {
            checkoutIntake.setAcceptingNewOrders(true);
        }
    }

    @Test void pausesNewOrdersWithoutBlockingReplayOrExistingOrderFulfillment() throws Exception {
        Products product = product(4);
        var orderRequest = request(List.of(new OrderItemRequest(product.getId(), 1)));
        String existingKey = UUID.randomUUID().toString();
        String newKey = UUID.randomUUID().toString();
        var existing = orderService.createOrder(orderRequest, existingKey, null, buyer).order();
        var refundable = order(product(1), 1);
        var buyerSession = session(buyer);
        long orderCount = orders.count();

        checkoutIntake.setAcceptingNewOrders(false);
        try {
            mvc.perform(get("/api/orders/checkout-fee").session(buyerSession))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.acceptingNewOrders").value(false));
            mvc.perform(post("/api/orders").session(buyerSession).with(csrf(mvc)).header("Idempotency-Key", newKey)
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(orderRequest)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ORDER_08"));
            assertThat(orders.count()).isEqualTo(orderCount);
            stock(product, 3, 1);

            mvc.perform(post("/api/orders").session(buyerSession).with(csrf(mvc)).header("Idempotency-Key", existingKey)
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(orderRequest)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderId").value(existing.getOrderId()));
            var changed = request(List.of(new OrderItemRequest(product.getId(), 2)));
            mvc.perform(post("/api/orders").session(buyerSession).with(csrf(mvc)).header("Idempotency-Key", existingKey)
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(changed)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_05"));
            mvc.perform(get("/api/orders/submission").session(buyerSession).header("Idempotency-Key", existingKey))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderId").value(existing.getOrderId()));
            var work = approval(existing);
            payments.completeApproval(work.paymentId(), response(work, "DONE"));
            expectOrderPaymentResult(existing, buyerSession, "PAID");
            var shipped = shipping.change(existing.getOrderId(), shippingChange(Action.SHIP, 0L, "0000000123"), admin);
            assertThat(shipped.tracking().status()).isEqualTo(ShippingStatus.SHIPPED);

            var refundablePayment = approval(refundable);
            payments.completeApproval(refundablePayment.paymentId(), response(refundablePayment, "DONE"));
            var refund = payments.prepareCancellation(refundablePayment.paymentId(), "합성 전체 환불", UUID.randomUUID().toString(),
                "test-fingerprint", buyer.getUsername());
            payments.completeCancellation(refund.cancellationId(), response(refundablePayment, "CANCELED"));
            expectOrderPaymentResult(refundable, buyerSession, "PAYMENT_CANCELED");
            verifyNoInteractions(tossPaymentsClient);
        } finally {
            checkoutIntake.setAcceptingNewOrders(true);
        }

        mvc.perform(get("/api/orders/checkout-fee").session(buyerSession))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.acceptingNewOrders").value(true));
        mvc.perform(post("/api/orders").session(buyerSession).with(csrf(mvc)).header("Idempotency-Key", newKey)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(orderRequest)))
            .andExpect(status().isCreated());
        stock(product, 2, 1);
    }

    @Test void lastUnitCanOnlyBeReservedOnceAcrossConcurrentTransactions() throws Exception {
        Products product = product(1);
        AtomicInteger success = new AtomicInteger(), rejected = new AtomicInteger();
        Runnable buy = () -> {
            try { order(product, 1); success.incrementAndGet(); }
            catch (NanacocoaException e) { assertThat(e.getErrorCode()).isEqualTo(INSUFFICIENT_STOCK); rejected.incrementAndGet(); }
        };
        parallel(buy, buy);
        assertThat(success.get()).isEqualTo(1); assertThat(rejected.get()).isEqualTo(1); stock(product, 0, 1);
    }

    @Test void insufficientSecondItemRollsBackFirstReservationAndEntireOrder() {
        Products first = product(5), second = product(0); long count = orders.count();
        String key = UUID.randomUUID().toString();
        var submission = request(List.of(new OrderItemRequest(first.getId(), 2), new OrderItemRequest(second.getId(), 1)));
        assertThatThrownBy(() -> orderService.createOrder(submission, key, null, buyer))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(INSUFFICIENT_STOCK));
        stock(first, 5, 0); stock(second, 0, 0); assertThat(orders.count()).isEqualTo(count);
        assertThatThrownBy(() -> orderService.getSubmission(key, null, buyer))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(NOT_FOUND_ORDER));
        productsService.updateInventory(second.getId(),
            new UpdateInventoryRequest(1L, SaleStatus.ON_SALE, second.getStockVersion()), admin);
        assertThat(orderService.createOrder(submission, key, null, buyer).created()).isTrue();
        stock(first, 3, 2); stock(second, 0, 1);
    }

    @Test void sameSubmissionConvergesOnOneOrderAndReservationAtLastUnit() throws Exception {
        Products product = product(1);
        String key = UUID.randomUUID().toString();
        var request = request(List.of(new OrderItemRequest(product.getId(), 1)));
        Queue<OrderService.Submission> results = new ConcurrentLinkedQueue<>();
        long count = orders.count();
        Runnable submit = () -> results.add(orderService.createOrder(request, key, null, buyer));
        parallel(submit, submit);

        assertThat(results).extracting(OrderService.Submission::created).containsExactlyInAnyOrder(true, false);
        assertThat(results.stream().map(result -> result.order().getOrderId()).distinct()).hasSize(1);
        assertThat(orders.count()).isEqualTo(count + 1);
        stock(product, 0, 1);
        verifyNoInteractions(tossPaymentsClient);
    }

    @Test void differentConcurrentPayloadsWithSameKeyConflictBeforeCheckingStock() throws Exception {
        Products product = product(1);
        String key = UUID.randomUUID().toString();
        var items = List.of(new OrderItemRequest(product.getId(), 1));
        var created = new AtomicInteger();
        var conflicts = new AtomicInteger();
        java.util.function.Consumer<CreateOrderRequest> submit = request -> {
            try {
                assertThat(orderService.createOrder(request, key, null, buyer).created()).isTrue();
                created.incrementAndGet();
            } catch (NanacocoaException e) {
                assertThat(e.getErrorCode()).isEqualTo(ORDER_SUBMISSION_CONFLICT);
                conflicts.incrementAndGet();
            }
        };
        parallel(() -> submit.accept(request(items)),
            () -> submit.accept(new CreateOrderRequest("테스트", "010-0000-0000", "다른 배송지", null, items)));
        assertThat(created.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);
        stock(product, 0, 1);
    }

    @Test void incidentTraceCoversCsrfAuthenticationAndUncertainPayment() throws Exception {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("nanacocoa.incident");
        var captured = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        captured.start();
        logger.addAppender(captured);
        try {
            var order = order(product(1), 1);
            String endpoint = "/api/payments/confirm";
            String paymentKey = "incident-private-key-marker";
            String payload = json.writeValueAsString(new ConfirmPaymentRequest(paymentKey, order.getOrderId(), order.getTotalAmount()));
            String key = UUID.randomUUID().toString();
            var forbidden = mvc.perform(post(endpoint).queryParam("trace", "query-marker"))
                .andExpect(status().isForbidden()).andReturn().getResponse();
            var unauthorized = mvc.perform(post(endpoint).with(csrf(mvc)))
                .andExpect(status().isUnauthorized()).andReturn().getResponse();
            var adminDenied = mvc.perform(post("/api/admin/payment-operations/APPROVAL/1/reconcile")
                    .session(session(buyer)).with(csrf(mvc)))
                .andExpect(status().isForbidden()).andReturn().getResponse();
            when(tossPaymentsClient.confirm(eq(paymentKey), eq(order.getOrderId()), eq(order.getTotalAmount()), anyString()))
                .thenThrow(new com.nanacocoa.server.payment.pg.TossPaymentsException(
                    com.nanacocoa.server.payment.pg.TossPaymentsException.Kind.UNCERTAIN, "PG_TIMEOUT", "provider-marker"));
            var pending = mvc.perform(post(endpoint).session(session(buyer)).with(csrf(mvc))
                    .header("Idempotency-Key", key).header("X-Request-Id", "spoof-marker")
                    .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse();
            when(tossPaymentsClient.isDisabled()).thenReturn(true);
            var unavailable = mvc.perform(post(endpoint).session(session(buyer)).with(csrf(mvc))
                    .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isServiceUnavailable()).andReturn().getResponse();
            var responses = List.of(forbidden, unauthorized, adminDenied, pending, unavailable);
            var outcomes = List.of("CSRF_REJECTED", "UNAUTHENTICATED", "FORBIDDEN", "PENDING", "INTERNAL_ERROR");
            assertThat(captured.list).hasSize(outcomes.size());
            for (int i = 0; i < outcomes.size(); i++) {
                String line = captured.list.get(i).getFormattedMessage();
                assertThat(line).doesNotContain("-marker", key, order.getOrderId());
                var event = json.readTree(line.substring("INCIDENT_EVENT ".length()));
                assertThat(event.path("id").asText()).isEqualTo(responses.get(i).getHeader("X-Request-Id"));
                assertThat(event.path("httpStatus").asInt()).isEqualTo(responses.get(i).getStatus());
                assertThat(event.path("result").asText()).isEqualTo(outcomes.get(i));
            }
            verify(tossPaymentsClient).confirm(eq(paymentKey), eq(order.getOrderId()), eq(order.getTotalAmount()), anyString());
        } finally {
            logger.detachAppender(captured);
            captured.stop();
        }
    }

    @Test void submissionHttpContractScopesKeysAndReplaysStoredOrder() throws Exception {
        Products first = product(2), second = product(1);
        String endpoint = "/api/orders";
        String lookup = endpoint + "/submission";
        String key = UUID.randomUUID().toString();
        MockHttpSession owner = session(buyer), other = session(admin);
        var accountResponse = mvc.perform(get("/api/auth/session").session(owner)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String account = json.readTree(accountResponse).path("checkoutAccount").asText();
        mvc.perform(get("/api/auth/session").session(session(buyer)))
            .andExpect(jsonPath("$.checkoutAccount").value(account));
        var firstItem = new OrderItemRequest(first.getId(), 1);
        var secondItem = new OrderItemRequest(second.getId(), 1);
        String payload = json.writeValueAsString(request(List.of(firstItem, secondItem)));
        mvc.perform(post(endpoint).session(owner).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden());
        mvc.perform(post(endpoint).session(owner).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isBadRequest());
        mvc.perform(post(endpoint).session(owner).with(csrf(mvc)).header("Idempotency-Key", "1-2-3-4-5")
                .contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isBadRequest());
        mvc.perform(get(lookup).session(owner).header("Idempotency-Key", key)).andExpect(status().isNotFound());
        mvc.perform(get(lookup).session(owner)).andExpect(status().isBadRequest());
        mvc.perform(get(lookup).header("Idempotency-Key", key)).andExpect(status().isUnauthorized());

        var creation = mvc.perform(post(endpoint).session(owner).with(csrf(mvc)).header("Idempotency-Key", key)
                .header("X-Checkout-Account", account).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().exists("X-Request-Id"))
            .andExpect(jsonPath("$.data.canStartPayment").value(true))
            .andReturn().getResponse().getContentAsString();
        var stored = json.readTree(creation).path("data");
        String orderId = stored.path("orderId").asText();
        String expiresAt = stored.path("reservationExpiresAt").asText();
        assertThat(jdbc.queryForObject("select reservation_expires_at from orders where order_id = ?",
            LocalDateTime.class, orderId)).isEqualTo(LocalDateTime.parse(expiresAt));
        jdbc.update("update products set price = ? where id = ?", 60000L, first.getId());
        String replay = json.writeValueAsString(new CreateOrderRequest(" 테스트 ", " 010-0000-0000 ",
            " 테스트 배송지 ", "  ", List.of(secondItem, firstItem)));
        mvc.perform(post(endpoint).session(owner).with(csrf(mvc)).header("Idempotency-Key", key.toUpperCase(Locale.ROOT))
                .contentType(MediaType.APPLICATION_JSON).content(replay))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderId").value(orderId))
            .andExpect(jsonPath("$.data.totalAmount").value(82000))
            .andExpect(jsonPath("$.data.reservationExpiresAt").value(expiresAt));
        mvc.perform(get(lookup).session(owner).header("Idempotency-Key", key))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.orderId").value(orderId))
            .andExpect(jsonPath("$.data.reservationExpiresAt").value(expiresAt));
        mvc.perform(get(lookup).session(other).header("Idempotency-Key", key)).andExpect(status().isNotFound());
        mvc.perform(get(lookup).session(other).header("Idempotency-Key", key).header("X-Checkout-Account", account))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_06"));
        mvc.perform(post(endpoint).session(other).with(csrf(mvc)).header("Idempotency-Key", key)
                .header("X-Checkout-Account", account).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_06"));
        String otherPayload = json.writeValueAsString(request(List.of(firstItem)));
        mvc.perform(post(endpoint).session(other).with(csrf(mvc)).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(otherPayload))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.orderId").value(org.hamcrest.Matchers.not(orderId)));
        stock(first, 0, 2); stock(second, 0, 1);
        verifyNoInteractions(tossPaymentsClient);
    }

    @Test void recoveryReportsExpiredAndCanceledOrdersWithoutRenewal() {
        Products product = product(1);
        String key = UUID.randomUUID().toString();
        var request = request(List.of(new OrderItemRequest(product.getId(), 1)));
        var original = orderService.createOrder(request, key, null, buyer).order();
        makeExpired(original);
        var expired = orderService.getSubmission(key, null, buyer);
        assertThat(expired.isCanStartPayment()).isFalse();
        stock(product, 0, 1);
        expiration.expire(original.getOrderId());
        var replay = orderService.createOrder(request, key, null, buyer);
        assertThat(replay.created()).isFalse();
        assertThat(replay.order().getOrderId()).isEqualTo(original.getOrderId());
        assertThat(replay.order().getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(replay.order().getReservationExpiresAt()).isEqualTo(expired.getReservationExpiresAt());
        stock(product, 1, 0);
    }

    @Test void stoppedAndOversizedOrdersAreRejected() {
        Products product = product(2);
        productsService.updateInventory(product.getId(), new UpdateInventoryRequest(2L, SaleStatus.STOPPED, product.getStockVersion()), admin);
        assertThatThrownBy(() -> order(product, 1)).isInstanceOf(NanacocoaException.class);
        Products current = products.findById(product.getId()).orElseThrow();
        productsService.updateInventory(product.getId(), new UpdateInventoryRequest(2L, SaleStatus.ON_SALE, current.getStockVersion()), admin);
        assertThatThrownBy(() -> order(product, 3)).isInstanceOf(NanacocoaException.class); stock(product, 2, 0);
    }

    @Test void definitiveFailureReleasesOnceAndRetryMustReacquireStock() {
        Products product = product(1); OrderResponse order = order(product, 1); var work = approval(order);
        payments.failApproval(work.paymentId(), "DECLINED", "거절"); payments.failApproval(work.paymentId(), "DECLINED", "거절"); stock(product, 1, 0);
        order(product, 1);
        assertThatThrownBy(() -> approval(order)).isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(INSUFFICIENT_STOCK));
        stock(product, 0, 1);
    }

    @Test void reservationRetryReacquiresOnceWithoutExtendingExpiry() {
        Products product = product(1); var order = order(product, 1); var work = approval(order);
        payments.failApproval(work.paymentId(), "DECLINED", "거절");
        var first = orderService.reserveForRetry(order.getOrderId(), buyer);
        var second = orderService.reserveForRetry(order.getOrderId(), buyer);
        assertThat(first.getReservationExpiresAt()).isEqualTo(second.getReservationExpiresAt());
        stock(product, 0, 1);
        orderService.cancelUnpaid(order.getOrderId(), buyer);
        assertThatThrownBy(() -> orderService.reserveForRetry(order.getOrderId(), buyer)).isInstanceOf(NanacocoaException.class);
        stock(product, 1, 0);
    }

    @Test void retryAfterDefinitiveFailureReacquiresAvailableStock() {
        Products product = product(1); OrderResponse order = order(product, 1); var first = approval(order);
        payments.failApproval(first.paymentId(), "DECLINED", "거절"); var second = approval(order); stock(product, 0, 1);
        payments.completeApproval(second.paymentId(), response(second, "DONE")); stock(product, 0, 0);
    }

    @Test void uncertainApprovalAndLateRecoveryKeepReservedStockAfterExpiry() {
        Products product = product(1); OrderResponse order = order(product, 1); var work = approval(order);
        payments.recordUncertainApproval(work.paymentId(), "TIMEOUT", "결과 불확실"); makeExpired(order); expiration.expire(order.getOrderId()); stock(product, 0, 1);
        payments.completeApproval(work.paymentId(), response(work, "DONE")); payments.completeApproval(work.paymentId(), response(work, "DONE")); stock(product, 0, 0);
        assertThat(orders.findByOrderId(order.getOrderId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test void compensationReleasesOnceAndRejectsLateSuccess() {
        Products product = product(1); var work = approval(order(product, 1)); payments.requestCompensation(work.paymentId(), "INTERNAL", "실패");
        payments.completeCompensation(work.paymentId(), response(work, "CANCELED")); payments.completeCompensation(work.paymentId(), response(work, "CANCELED")); stock(product, 1, 0);
        assertThatThrownBy(() -> payments.completeApproval(work.paymentId(), response(work, "DONE"))).isInstanceOf(NanacocoaException.class); stock(product, 1, 0);
    }

    @Test
    void terminalApprovalRecoveryKeepsStockOnMismatchAndReleasesItOnce() {
        Products product = product(1);
        OrderResponse order = order(product, 1);
        var work = approval(order);
        payments.requestCompensation(work.paymentId(), "INTERNAL", "확정 실패");
        when(tossPaymentsClient.findByOrderId(order.getOrderId())).thenReturn(
            new TossPaymentResponse("other-key", work.orderId(), work.amount(), "EXPIRED", null, null, List.of()),
            response(work, "EXPIRED"));

        jdbc.update("update payments set next_retry_at = ? where id = ?", LocalDateTime.now().minusMinutes(1), work.paymentId());
        paymentRecovery.reconcileDueApprovals(100);
        stock(product, 0, 1);
        var pending = paymentRepository.findById(work.paymentId()).orElseThrow();
        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(pending.getRecoveryAction()).isEqualTo(PaymentRecoveryAction.COMPENSATE_APPROVAL);
        assertThat(pending.getFailureCode()).isEqualTo("PG_PAYMENT_MISMATCH");
        assertThat(pending.getNextRetryAt()).isAfter(LocalDateTime.now());

        jdbc.update("update payments set next_retry_at = ? where id = ?", LocalDateTime.now().minusMinutes(1), work.paymentId());
        paymentRecovery.reconcileDueApprovals(100);
        paymentRecovery.reconcileDueApprovals(100);
        stock(product, 1, 0);
        assertThat(paymentRepository.findById(work.paymentId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.FAILED);
        Order restored = orders.findByOrderId(order.getOrderId()).orElseThrow();
        assertThat(restored.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(restored.getStockState()).isEqualTo(StockState.RELEASED);
        verify(tossPaymentsClient, times(2)).findByOrderId(order.getOrderId());
    }

    @Test void unpaidExpiryAndCancellationReleaseExactlyOnce() {
        Products product = product(2); var order = order(product, 2); makeExpired(order);
        expiration.expire(order.getOrderId()); expiration.expire(order.getOrderId()); orderService.cancelUnpaid(order.getOrderId(), buyer); stock(product, 2, 0);
        assertThatThrownBy(() -> approval(order)).isInstanceOf(NanacocoaException.class);
    }

    @Test void ownerCancellationDoesNotAllowAnotherMembersOrder() throws Exception {
        Products product = product(1);
        var order = order(product, 1);
        var endpoint = "/api/orders/" + order.getOrderId() + "/cancel";
        var ownerSession = session(buyer);

        mvc.perform(post(endpoint).session(ownerSession))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post(endpoint).session(session(identity(false))).with(csrf(mvc)))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_01"));
        stock(product, 0, 1);

        mvc.perform(post(endpoint).session(ownerSession).with(csrf(mvc))).andExpect(status().isOk());
        stock(product, 1, 0);
    }

    @Test void canceledSaleRequiresAdminInspectionAndConcurrentRestockIsIdempotent() throws Exception {
        Products product = product(1); var order = order(product, 1); var work = approval(order);
        payments.completeApproval(work.paymentId(), response(work, "DONE"));
        var cancel = payments.prepareCancellation(work.paymentId(), "반품", "cancel-"+UUID.randomUUID(), "fingerprint", buyer.getUsername());
        payments.completeCancellation(cancel.cancellationId(), response(work, "CANCELED")); payments.completeCancellation(cancel.cancellationId(), response(work, "CANCELED")); stock(product, 0, 0);
        assertThatThrownBy(() -> orderService.restock(order.getOrderId(), "검수", buyer)).isInstanceOfSatisfying(NanacocoaException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ADMIN_ACCESS_REQUIRED));
        parallel(() -> orderService.restock(order.getOrderId(), "미출고 검수", admin), () -> orderService.restock(order.getOrderId(), "미출고 검수", admin)); stock(product, 1, 0);
    }

    @Test void inventoryAdjustmentCannotOverwriteAConcurrentReservation() {
        Products product = product(2); order(product, 1);
        assertThatThrownBy(() -> productsService.updateInventory(product.getId(), new UpdateInventoryRequest(10L, SaleStatus.ON_SALE, product.getStockVersion()), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(STOCK_CONFLICT)); stock(product, 1, 1);
        Products current = products.findById(product.getId()).orElseThrow();
        productsService.updateInventory(product.getId(), new UpdateInventoryRequest(10L, SaleStatus.ON_SALE, current.getStockVersion()), admin); stock(product, 10, 1);
    }

    @Test void approvalAndCancellationRaceCannotReleaseAnActivePaymentReservation() throws Exception {
        Products product = product(1); var order = order(product, 1);
        parallel(() -> { try { approval(order); } catch (NanacocoaException e) { assertThat(e.getErrorCode()).isEqualTo(PAYMENT_ALREADY_PROCESSED); } },
            () -> { try { orderService.cancelUnpaid(order.getOrderId(), buyer); } catch (NanacocoaException e) { assertThat(e.getErrorCode()).isEqualTo(INVALID_PAYMENT_STATUS); } });
        var persisted = orders.findByOrderId(order.getOrderId()).orElseThrow();
        if (persisted.getStatus() == OrderStatus.PAYMENT_PENDING) stock(product, 0, 1);
        else { assertThat(persisted.getStatus()).isEqualTo(OrderStatus.CANCELED); stock(product, 1, 0); }
    }

    @Test void expiredOrderCannotEnterApprovalDuringConcurrentExpiry() throws Exception {
        Products product = product(1); var order = order(product, 1); makeExpired(order);
        parallel(() -> assertThatThrownBy(() -> approval(order)).isInstanceOf(NanacocoaException.class), () -> expiration.expire(order.getOrderId())); stock(product, 1, 0);
        assertThat(orders.findByOrderId(order.getOrderId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELED);
    }

    Order legacyOrder(Products product) {
        Order legacy = Order.create("legacy-"+UUID.randomUUID(), members.findByEmail(buyer.getUsername()).orElseThrow(), "테스트", "010-0000-0000", "테스트", null);
        legacy.addItem(product, 1);
        return legacy;
    }

    @Test void legacyOrdersCannotStartNewApprovalsOrFabricateInventory() {
        Products product = product(1);
        OrderResponse order = OrderResponse.from(orders.saveAndFlush(legacyOrder(product)));
        assertThatThrownBy(() -> approval(order)).isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ORDER_RESERVATION_EXPIRED));
        stock(product, 1, 0);
    }

    @Test void legacyPendingApprovalCanRecoverWithoutCreatingStock() {
        Products product = product(0);
        Order legacy = legacyOrder(product); legacy.startPayment(); legacy = orders.saveAndFlush(legacy);
        var payment = com.nanacocoa.server.payment.entity.Payment.pending(legacy, UUID.randomUUID().toString(), UUID.randomUUID().toString(), "fingerprint", UUID.randomUUID().toString(), 41000, LocalDateTime.now());
        payment = paymentRepository.saveAndFlush(payment);
        payments.completeApproval(payment.getId(), new TossPaymentResponse(payment.getPaymentKey(), legacy.getOrderId(), 41000L, "DONE", "카드", OffsetDateTime.now(), List.of()));
        stock(product, 0, 0);
        assertThat(orders.findByOrderId(legacy.getOrderId()).orElseThrow().getStockState()).isEqualTo(StockState.LEGACY);
    }

    @Test void concurrentApprovalCompletionAndExpiryKeepSoldStock() throws Exception {
        Products product = product(1); var order = order(product, 1); var work = approval(order); makeExpired(order);
        parallel(() -> payments.completeApproval(work.paymentId(), response(work, "DONE")), () -> expiration.expire(order.getOrderId()));
        stock(product, 0, 0);
        assertThat(orders.findByOrderId(order.getOrderId()).orElseThrow().getStockState()).isEqualTo(StockState.SOLD);
    }

    @Test void oppositeMultiProductRequestOrderDoesNotDeadlock() throws Exception {
        Products first = product(2), second = product(2);
        parallel(() -> submitNewOrder(request(List.of(new OrderItemRequest(first.getId(), 1), new OrderItemRequest(second.getId(), 1))), buyer),
            () -> submitNewOrder(request(List.of(new OrderItemRequest(second.getId(), 1), new OrderItemRequest(first.getId(), 1))), buyer));
        stock(first, 0, 2); stock(second, 0, 2);
    }

    @Test void adminCannotRestockPaidOrderBeforeCancellation() {
        Products product = product(1); var order = order(product, 1); var work = approval(order);
        payments.completeApproval(work.paymentId(), response(work, "DONE"));
        assertThatThrownBy(() -> orderService.restock(order.getOrderId(), "검수", admin)).isInstanceOf(NanacocoaException.class); stock(product, 0, 0);
    }

    @Test void inventoryHttpApiEnforcesRoleValidationAndPersistsAvailability() throws Exception {
        Products product = product(0); String path = "/api/products/"+product.getId()+"/inventory";
        String payload = "{\"stockQuantity\":2,\"saleStatus\":\"ON_SALE\",\"expectedVersion\":0}";
        mvc.perform(put(path).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isUnauthorized());
        mvc.perform(put(path).session(session(buyer)).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isForbidden());
        mvc.perform(put(path).session(session(admin)).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload.replace(":2,", ":-1,"))).andExpect(status().isBadRequest());
        mvc.perform(put(path).session(session(admin)).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.stockQuantity").value(2)).andExpect(jsonPath("$.data.availability").value("ON_SALE"));
        for (MockHttpSession identity : List.of(session(buyer), session(admin))) {
            mvc.perform(get("/api/products/"+product.getId()).session(identity)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stockQuantity").doesNotExist())
                .andExpect(jsonPath("$.data.reservedQuantity").doesNotExist())
                .andExpect(jsonPath("$.data.stockVersion").doesNotExist());
            mvc.perform(get("/api/products").session(identity)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].stockQuantity").isEmpty())
                .andExpect(jsonPath("$.data[*].reservedQuantity").isEmpty())
                .andExpect(jsonPath("$.data[*].stockVersion").isEmpty());
        }
        mvc.perform(get("/api/products/"+product.getId())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.stockQuantity").doesNotExist())
            .andExpect(jsonPath("$.data.reservedQuantity").doesNotExist())
            .andExpect(jsonPath("$.data.stockVersion").doesNotExist());
        mvc.perform(get("/api/products")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[*].stockQuantity").isEmpty())
            .andExpect(jsonPath("$.data[*].reservedQuantity").isEmpty())
            .andExpect(jsonPath("$.data[*].stockVersion").isEmpty());
        mvc.perform(get("/api/products/inventory")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/inventory").session(session(buyer))).andExpect(status().isForbidden());
        mvc.perform(get("/api/products/inventory").session(session(admin))).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[?(@.id == " + product.getId() + ")].stockQuantity").value(org.hamcrest.Matchers.contains(2)));
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(get("/api/products/inventory").session(session(admin))).andExpect(status().isForbidden());
        order(product, 2); mvc.perform(get("/api/products/"+product.getId())).andExpect(jsonPath("$.data.availability").value("SOLD_OUT"));
    }

    @Test void inventorySearchFiltersAndPaginatesWithCurrentAdminPermission() throws Exception {
        var first = product(3);
        var soldOut = product(0);
        var stopped = product(1);
        String prefix = "review-%_" + UUID.randomUUID();
        first.setName(prefix + "-1");
        soldOut.setName(prefix + "-2");
        stopped.setName(prefix + "-3");
        stopped.updateInventory(4, SaleStatus.STOPPED, stopped.getStockVersion());
        for (var item : List.of(first, soldOut, stopped)) {
            item.setCreatedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
            products.saveAndFlush(item);
        }

        String path = "/api/products/inventory/search";
        var operator = session(admin);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).session(session(buyer))).andExpect(status().isForbidden());
        mvc.perform(get(path).session(operator).param("q", prefix.toUpperCase(java.util.Locale.ROOT)).param("size", "2"))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.totalElements").value(3)).andExpect(jsonPath("$.data.totalPages").value(2))
            .andExpect(jsonPath("$.data.items[0].id").value(stopped.getId()))
            .andExpect(jsonPath("$.data.items[1].id").value(soldOut.getId()));
        mvc.perform(get(path).session(operator).param("q", prefix).param("size", "2").param("page", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].id").value(first.getId()));
        mvc.perform(get(path).session(operator).param("q", prefix).param("size", "2").param("page", "10"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty())
            .andExpect(jsonPath("$.data.totalElements").value(3));

        for (var item : List.of(first, soldOut, stopped)) {
            mvc.perform(get(path).session(operator).param("q", prefix).param("availability", item.getAvailability()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(item.getId()))
                .andExpect(jsonPath("$.data.items[0].availability").value(item.getAvailability()));
        }
        mvc.perform(get(path).session(operator).param("q", prefix + "-absent"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
        for (String[] invalid : List.of(new String[]{"availability", "UNKNOWN"}, new String[]{"page", "-1"},
                new String[]{"size", "101"}, new String[]{"page", "999999999"}, new String[]{"page", "NaN"},
                new String[]{"q", "a".repeat(256)})) {
            mvc.perform(get(path).session(operator).param(invalid[0], invalid[1])).andExpect(status().isBadRequest());
        }
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(get(path).session(operator)).andExpect(status().isForbidden());
    }

    @Test void inventoryActivationCandidatesFilterAndPageWithCurrentDatabasePermission() throws Exception {
        var first = product(3);
        var second = product(5);
        var active = product(7);
        var empty = product(0);
        var reservedOnly = product(2);
        String term = "activate-%_" + UUID.randomUUID();
        for (var item : List.of(first, second, active, empty, reservedOnly)) {
            item.setName(term + "-" + item.getId());
            item.setCreatedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
            products.saveAndFlush(item);
        }
        order(reservedOnly, 2);
        stopSale(first);
        var secondStopped = stopSale(second);
        stopSale(empty);
        stopSale(reservedOnly);

        String path = "/api/products/inventory/activation-candidates";
        var operator = session(admin);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).session(session(buyer))).andExpect(status().isForbidden());
        mvc.perform(get(path).session(operator).param("q", " " + term.toUpperCase(Locale.ROOT) + " ").param("size", "1"))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.totalElements").value(2)).andExpect(jsonPath("$.data.totalPages").value(2))
            .andExpect(jsonPath("$.data.items[0].productId").value(second.getId().toString()))
            .andExpect(jsonPath("$.data.items[0].stockQuantity").value("5"))
            .andExpect(jsonPath("$.data.items[0].stockVersion").value(Long.toString(secondStopped.stockVersion())));
        mvc.perform(get(path).session(operator).param("q", term).param("size", "1").param("page", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].productId").value(first.getId().toString()));
        mvc.perform(get(path).session(operator).param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get(path).session(operator).param("page", "-1")).andExpect(status().isBadRequest());
        stock(reservedOnly, 0, 2);
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(get(path).session(operator)).andExpect(status().isForbidden());
    }

    @Test void inventoryActivationEnforcesVersionAndPermissionWithoutChangingQuantities() throws Exception {
        var candidate = product(6);
        order(candidate, 2);
        var stopped = stopSale(candidate);
        var operator = session(admin);
        String path = "/api/products/" + candidate.getId() + "/inventory/activate";
        String body = "{\"expectedVersion\":\"" + stopped.stockVersion() + "\"}";
        mvc.perform(get("/api/products/" + candidate.getId())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.availability").value("STOPPED"));
        assertThatThrownBy(() -> order(candidate, 1)).isInstanceOf(NanacocoaException.class);

        mvc.perform(post(path).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(path).session(session(buyer)).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());
        mvc.perform(post(path).session(operator).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        var updated = productsService.updateInventory(candidate.getId(),
            new UpdateInventoryRequest(5L, SaleStatus.STOPPED, stopped.stockVersion()), admin);
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCTS_07"));
        String current = "{\"expectedVersion\":\"" + updated.stockVersion() + "\"}";
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(current))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.availability").value("ON_SALE"))
            .andExpect(jsonPath("$.data.stockQuantity").value(5)).andExpect(jsonPath("$.data.reservedQuantity").value(2));
        stock(candidate, 5, 2);
        var actual = products.findById(candidate.getId()).orElseThrow();
        assertThatThrownBy(() -> productsService.activateInventorySale(candidate.getId(), actual.getStockVersion(), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(STOCK_CONFLICT));
        var empty = product(0);
        var emptyStopped = stopSale(empty);
        assertThatThrownBy(() -> productsService.activateInventorySale(empty.getId(), emptyStopped.stockVersion(), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(STOCK_CONFLICT));
        var history = productsService.inventoryHistory(candidate.getId(), 0, 20, admin);
        assertThat(history.totalElements()).isEqualTo(3);
        assertThat(history.items().get(0).previousSaleStatus()).isEqualTo(SaleStatus.STOPPED);
        assertThat(history.items().get(0).newSaleStatus()).isEqualTo(SaleStatus.ON_SALE);
        assertThat(history.items().get(0).previousStockQuantity()).isEqualTo(5);
        assertThat(history.items().get(0).newStockQuantity()).isEqualTo(5);
        mvc.perform(get("/api/products/" + candidate.getId())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.availability").value("ON_SALE"));
        order(candidate, 1);
        stock(candidate, 4, 3);

        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(current))
            .andExpect(status().isForbidden());
    }

    @Test void concurrentInventoryActivationWritesExactlyOneHistoryEntry() throws Exception {
        var candidate = product(4);
        var stopped = stopSale(candidate);
        var successes = new AtomicInteger();
        Runnable activate = () -> {
            try {
                productsService.activateInventorySale(candidate.getId(), stopped.stockVersion(), admin);
                successes.incrementAndGet();
            } catch (NanacocoaException e) {
                assertThat(e.getErrorCode()).isEqualTo(STOCK_CONFLICT);
            }
        };
        parallel(activate, activate);
        assertThat(successes.get()).isEqualTo(1);
        stock(candidate, 4, 0);
        var history = productsService.inventoryHistory(candidate.getId(), 0, 20, admin);
        assertThat(history.totalElements()).isEqualTo(2);
        assertThat(history.items()).filteredOn(item -> item.newSaleStatus() == SaleStatus.ON_SALE).hasSize(1);
    }

    private InventoryResponse stopSale(Products product) {
        var current = products.findById(product.getId()).orElseThrow();
        return productsService.updateInventory(current.getId(),
            new UpdateInventoryRequest(current.getStockQuantity(), SaleStatus.STOPPED, current.getStockVersion()), admin);
    }

    @Test void inventoryCsvReconcileComparesCurrentAvailableStockWithoutWriting() throws Exception {
        var matched = product(1);
        productsService.updateInventory(matched.getId(),
            new UpdateInventoryRequest(3L, SaleStatus.ON_SALE, matched.getStockVersion()), admin);
        order(matched, 3);
        var increase = product(4);
        var decrease = product(7);
        var duplicate = product(9);
        var invalidQuantity = product(5);
        List<Long> ids = List.of(matched.getId(), increase.getId(), decrease.getId(), duplicate.getId(), invalidQuantity.getId());
        var before = ids.stream().map(id -> InventoryResponse.from(products.findById(id).orElseThrow())).toList();
        var beforeHistory = productsService.inventoryHistory(matched.getId(), 0, 20, admin);
        String payload = json.writeValueAsString(Map.of("rows", List.of(
            Map.of("rowNumber", 5, "productId", decrease.getId().toString(), "stockQuantity", "2"),
            Map.of("rowNumber", 2, "productId", matched.getId().toString(), "stockQuantity", "0"),
            Map.of("rowNumber", 4, "productId", increase.getId().toString(), "stockQuantity", " 6 "),
            Map.of("rowNumber", 6, "productId", Long.toString(Long.MAX_VALUE), "stockQuantity", "1000000000"),
            Map.of("rowNumber", 7, "productId", duplicate.getId().toString(), "stockQuantity", "9"),
            Map.of("rowNumber", 8, "productId", "00" + duplicate.getId(), "stockQuantity", "invalid"),
            Map.of("rowNumber", 9, "productId", "9223372036854775808", "stockQuantity", "0"),
            Map.of("rowNumber", 10, "productId", invalidQuantity.getId().toString(), "stockQuantity", "1000000001")
        )));
        String path = "/api/products/inventory/csv-reconcile";
        var operator = session(admin);
        var response = mvc.perform(post(path).session(operator).with(csrf(mvc))
                .contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.counts.MATCHED").value(1))
            .andExpect(jsonPath("$.data.counts.MISMATCHED").value(2))
            .andExpect(jsonPath("$.data.counts.PRODUCT_NOT_FOUND").value(1))
            .andExpect(jsonPath("$.data.counts.DUPLICATE_PRODUCT").value(2))
            .andExpect(jsonPath("$.data.counts.INVALID_FIELDS").value(2))
            .andExpect(jsonPath("$.data.rows[*].rowNumber").value(org.hamcrest.Matchers.contains(2, 4, 5, 6, 7, 8, 9, 10)))
            .andExpect(jsonPath("$.data.rows[0].currentStockQuantity").value("0"))
            .andExpect(jsonPath("$.data.rows[0].difference").value("0"))
            .andExpect(jsonPath("$.data.rows[0].stockVersion").doesNotExist())
            .andExpect(jsonPath("$.data.rows[1].difference").value("2"))
            .andExpect(jsonPath("$.data.rows[1].stockVersion").value(Long.toString(increase.getStockVersion())))
            .andExpect(jsonPath("$.data.rows[1].saleStatus").value("ON_SALE"))
            .andExpect(jsonPath("$.data.rows[2].difference").value("-5"))
            .andExpect(jsonPath("$.data.rows[3].productId").value(Long.toString(Long.MAX_VALUE)))
            .andExpect(jsonPath("$.data.rows[3].stockQuantity").value("1000000000"))
            .andExpect(jsonPath("$.data.rows[3].status").value("PRODUCT_NOT_FOUND"))
            .andExpect(jsonPath("$.data.rows[4].currentStockQuantity").doesNotExist())
            .andExpect(jsonPath("$.data.rows[5].status").value("DUPLICATE_PRODUCT"))
            .andExpect(jsonPath("$.data.rows[5].productId").value(duplicate.getId().toString()))
            .andExpect(jsonPath("$.data.rows[6].reason").value("INVALID_PRODUCT_ID"))
            .andExpect(jsonPath("$.data.rows[7].reason").value("INVALID_STOCK_QUANTITY"))
            .andReturn().getResponse();
        assertThat(response.getContentAsString()).doesNotContain("9223372036854775808", "1000000001", "\"invalid\"");
        assertThat(ids.stream().map(id -> InventoryResponse.from(products.findById(id).orElseThrow())).toList())
            .isEqualTo(before);
        stock(matched, 0, 3);
        assertThat(productsService.inventoryHistory(matched.getId(), 0, 20, admin)).isEqualTo(beforeHistory);

        productsService.updateInventory(increase.getId(),
            new UpdateInventoryRequest(6L, SaleStatus.STOPPED, increase.getStockVersion()), admin);
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.rows[1].currentStockQuantity").value("6"))
            .andExpect(jsonPath("$.data.rows[1].status").value("MATCHED"));
    }

    @Test void inventoryAcceptanceReconcileReportsBothValuesWithoutChangingInventory() throws Exception {
        var matched = product(0);
        var stockMismatch = product(5);
        var stateMismatch = product(3);
        var stopped = stopSale(stateMismatch);
        var bothMismatch = product(6);
        var duplicate = product(9);
        var checkedProducts = List.of(matched, stockMismatch, stateMismatch, bothMismatch, duplicate);
        var before = checkedProducts.stream().map(item -> InventoryResponse.from(products.findById(item.getId()).orElseThrow())).toList();
        var histories = checkedProducts.stream().map(item -> productsService.inventoryHistory(item.getId(), 0, 20, admin)).toList();
        String path = "/api/products/inventory/acceptance-reconcile";
        String invalidText = "invalid-availability-text";
        var rows = List.of(
            acceptanceRow(5, bothMismatch.getId().toString(), "4", "STOPPED"),
            acceptanceRow(2, matched.getId().toString(), "0", "SOLD_OUT"),
            acceptanceRow(3, stockMismatch.getId().toString(), "4", "ON_SALE"),
            acceptanceRow(4, stateMismatch.getId().toString(), "3", "ON_SALE"),
            acceptanceRow(6, Long.toString(Long.MAX_VALUE), "0", "STOPPED"),
            acceptanceRow(7, duplicate.getId().toString(), "9", "ON_SALE"),
            acceptanceRow(8, "00" + duplicate.getId(), "9", invalidText),
            acceptanceRow(9, "9223372036854775808", "0", "STOPPED"),
            acceptanceRow(10, Long.toString(Long.MAX_VALUE - 1), "0", "ON_SALE"),
            acceptanceRow(11, Long.toString(Long.MAX_VALUE - 2), "2", "SOLD_OUT"),
            acceptanceRow(12, Long.toString(Long.MAX_VALUE - 3), "0", invalidText),
            acceptanceRow(13, Long.toString(Long.MAX_VALUE - 4), "1000000001", "STOPPED"));
        String payload = json.writeValueAsString(Map.of("rows", rows));
        var operator = session(admin);
        Instant started = Instant.now();
        var http = mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.rows[*].rowNumber").value(org.hamcrest.Matchers.contains(2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13)))
            .andExpect(jsonPath("$.data.counts.MATCHED").value(1))
            .andExpect(jsonPath("$.data.counts.STOCK_MISMATCH").value(1))
            .andExpect(jsonPath("$.data.counts.AVAILABILITY_MISMATCH").value(1))
            .andExpect(jsonPath("$.data.counts.STOCK_AND_AVAILABILITY_MISMATCH").value(1))
            .andExpect(jsonPath("$.data.counts.PRODUCT_NOT_FOUND").value(1))
            .andExpect(jsonPath("$.data.counts.DUPLICATE_PRODUCT").value(2))
            .andExpect(jsonPath("$.data.counts.INVALID_FIELDS").value(5))
            .andExpect(jsonPath("$.data.rows[0].currentAvailability").value("SOLD_OUT"))
            .andExpect(jsonPath("$.data.rows[1].stockQuantity").value("4"))
            .andExpect(jsonPath("$.data.rows[1].currentStockQuantity").value("5"))
            .andExpect(jsonPath("$.data.rows[2].expectedAvailability").value("ON_SALE"))
            .andExpect(jsonPath("$.data.rows[2].currentAvailability").value("STOPPED"))
            .andExpect(jsonPath("$.data.rows[4].productId").value(Long.toString(Long.MAX_VALUE)))
            .andExpect(jsonPath("$.data.rows[4].currentStockQuantity").doesNotExist())
            .andExpect(jsonPath("$.data.rows[6].productId").value(duplicate.getId().toString()))
            .andExpect(jsonPath("$.data.rows[6].status").value("DUPLICATE_PRODUCT"))
            .andExpect(jsonPath("$.data.rows[7].reason").value("INVALID_PRODUCT_ID"))
            .andExpect(jsonPath("$.data.rows[8].reason").value("INCONSISTENT_EXPECTATION"))
            .andExpect(jsonPath("$.data.rows[9].reason").value("INCONSISTENT_EXPECTATION"))
            .andExpect(jsonPath("$.data.rows[10].reason").value("INVALID_EXPECTED_AVAILABILITY"))
            .andExpect(jsonPath("$.data.rows[11].reason").value("INVALID_STOCK_QUANTITY"))
            .andReturn().getResponse();
        String response = http.getContentAsString();
        Instant checkedAt = Instant.parse(json.readTree(response).path("data").path("checkedAt").asText());
        assertThat(checkedAt).isBetween(started, Instant.now());
        assertThat(response).doesNotContain(invalidText, "9223372036854775808", "1000000001", admin.getUsername());
        assertThat(checkedProducts.stream().map(item -> InventoryResponse.from(products.findById(item.getId()).orElseThrow())).toList())
            .isEqualTo(before);
        assertThat(checkedProducts.stream().map(item -> productsService.inventoryHistory(item.getId(), 0, 20, admin)).toList())
            .isEqualTo(histories);

        productsService.updateInventory(stateMismatch.getId(), new UpdateInventoryRequest(2L, SaleStatus.ON_SALE, stopped.stockVersion()), admin);
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.rows[2].currentAvailability").value("ON_SALE"))
            .andExpect(jsonPath("$.data.rows[2].currentStockQuantity").value("2"))
            .andExpect(jsonPath("$.data.rows[2].status").value("STOCK_MISMATCH"));
    }

    @Test void inventoryAcceptanceReconcileRequiresCurrentAdminAndCsrf() throws Exception {
        String path = "/api/products/inventory/acceptance-reconcile";
        String payload = json.writeValueAsString(Map.of("rows", List.of(acceptanceRow(2, "1", "0", "STOPPED"))));
        var operator = session(admin);
        mvc.perform(post(path).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(post(path).session(session(buyer)).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get("/api/auth/csrf").session(operator)).andExpect(status().isOk());
        mvc.perform(post(path).session(operator).header("X-CSRF-TOKEN", "bad").contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test void inventoryAcceptanceReconcileEnforcesRequestShapeAndLimits() throws Exception {
        String path = "/api/products/inventory/acceptance-reconcile";
        var operator = session(admin);
        var rows = java.util.stream.IntStream.rangeClosed(2, 102).mapToObj(line -> acceptanceRow(line, "", "", "")).toList();
        var invalidRowSets = List.of(List.of(acceptanceRow(1, "1", "0", "STOPPED")),
            List.of(acceptanceRow(2, "1", "0", "STOPPED"), acceptanceRow(2, "2", "0", "STOPPED")),
            List.of(acceptanceRow(2, "1", "0", "X".repeat(65))), List.of(acceptanceRow(2, "1", "0", false)), rows);
        for (var invalidRows : invalidRowSets) {
            mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("rows", invalidRows))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_01"));
        }
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("rows", rows.subList(0, 100)))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.INVALID_FIELDS").value(100));
    }

    private static Map<String, Object> acceptanceRow(int line, String id, String stock, Object expectedAvailability) {
        return Map.of("rowNumber", line, "productId", id, "stockQuantity", stock, "expectedAvailability", expectedAvailability);
    }

    @Test void inventoryCsvAdjustmentReusesSnapshotVersionAndKeepsStockHistory() throws Exception {
        var stopped = product(3);
        productsService.updateInventory(stopped.getId(),
            new UpdateInventoryRequest(3L, SaleStatus.STOPPED, stopped.getStockVersion()), admin);
        long largeVersion = 9_007_199_254_740_993L;
        jdbc.update("update products set stock_version = ? where id = ?", largeVersion, stopped.getId());
        var reserved = product(6);
        order(reserved, 2);
        var changed = product(8);
        var unselected = product(9);
        var operator = session(admin);
        var productsInFile = List.of(stopped, reserved, changed, unselected);
        var csvRows = java.util.stream.IntStream.range(0, productsInFile.size()).mapToObj(index -> Map.of(
            "rowNumber", index + 2, "productId", productsInFile.get(index).getId().toString(), "stockQuantity", "2")).toList();
        var snapshot = mvc.perform(post("/api/products/inventory/csv-reconcile").session(operator).with(csrf(mvc))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("rows", csvRows))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.rows[0].stockVersion").value(Long.toString(largeVersion)))
            .andExpect(jsonPath("$.data.rows[0].saleStatus").value("STOPPED")).andReturn().getResponse();
        var rows = json.readTree(snapshot.getContentAsString()).path("data").path("rows");
        order(changed, 1);
        for (int i = 0; i < 3; i++) {
            var row = rows.get(i);
            String path = "/api/products/" + row.path("productId").asText() + "/inventory";
            String body = json.writeValueAsString(Map.of("stockQuantity", 2, "saleStatus", row.path("saleStatus").asText(),
                "expectedVersion", row.path("stockVersion").asText()));
            mvc.perform(put(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(i == 2 ? 409 : 200));
            mvc.perform(put(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCTS_07"));
        }
        stock(stopped, 2, 0);
        stock(reserved, 2, 2);
        stock(changed, 7, 1);
        stock(unselected, 9, 0);
        assertThat(products.findById(stopped.getId()).orElseThrow().getSaleStatus()).isEqualTo(SaleStatus.STOPPED);
        var history = productsService.inventoryHistory(stopped.getId(), 0, 20, admin);
        assertThat(history.totalElements()).isEqualTo(2);
        assertThat(history.items().get(0).previousStockQuantity()).isEqualTo(3);
        assertThat(history.items().get(0).newStockQuantity()).isEqualTo(2);
        assertThat(productsService.inventoryHistory(reserved.getId(), 0, 20, admin).totalElements()).isEqualTo(1);
        assertThat(productsService.inventoryHistory(changed.getId(), 0, 20, admin).totalElements()).isZero();
        assertThat(productsService.inventoryHistory(unselected.getId(), 0, 20, admin).totalElements()).isZero();
    }

    @Test void inventoryCsvReconcileChecksCsrfAndCurrentDatabasePermission() throws Exception {
        String path = "/api/products/inventory/csv-reconcile";
        String payload = "{\"rows\":[{\"rowNumber\":2,\"productId\":\"1\",\"stockQuantity\":\"0\"}]}";
        var operator = session(admin);
        mvc.perform(post(path).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(post(path).session(session(buyer)).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get("/api/auth/csrf").session(operator)).andExpect(status().isOk());
        mvc.perform(post(path).session(operator).header("X-CSRF-TOKEN", "bad")
                .contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test void inventoryCsvReconcileValidatesRequestShapeAndLimits() throws Exception {
        String path = "/api/products/inventory/csv-reconcile";
        var operator = session(admin);
        var rows = java.util.stream.IntStream.rangeClosed(2, 102)
            .mapToObj(line -> Map.of("rowNumber", line, "productId", "", "stockQuantity", "")).toList();
        for (String payload : List.of("{", "{}", "{\"rows\":[]}", "{\"rows\":[null]}",
                "{\"rows\":[{\"rowNumber\":1}]}", "{\"rows\":[{\"rowNumber\":2.0}]}",
                "{\"rows\":[{\"rowNumber\":2},{\"rowNumber\":2}]}",
                "{\"rows\":[{\"rowNumber\":2,\"productId\":9223372036854775807}]}",
                "{\"rows\":[{\"rowNumber\":2,\"stockQuantity\":\"" + "0".repeat(65) + "\"}]}",
                json.writeValueAsString(Map.of("rows", rows)))) {
            mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_01"));
        }
        mvc.perform(post(path).session(operator).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("rows", rows.subList(0, 100)))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.INVALID_FIELDS").value(100))
            .andExpect(jsonPath("$.data.rows[99].rowNumber").value(101));
    }

    @Test void inventoryAdjustmentHistoryKeepsManualChangesAndChecksCurrentPermissions() throws Exception {
        Products product = product(3);
        String path = "/api/products/" + product.getId() + "/inventory/history";
        MockHttpSession operator = session(admin);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).session(session(buyer))).andExpect(status().isForbidden());
        mvc.perform(get(path).session(operator)).andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get("/api/products/" + Long.MAX_VALUE + "/inventory/history").session(operator))
            .andExpect(status().isNotFound());
        mvc.perform(get(path).session(operator).param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get(path).session(operator).param("page", "-1")).andExpect(status().isBadRequest());

        var changed = productsService.updateInventory(product.getId(),
            new UpdateInventoryRequest(8L, SaleStatus.ON_SALE, product.getStockVersion()), admin);
        var stopped = productsService.updateInventory(product.getId(),
            new UpdateInventoryRequest(8L, SaleStatus.STOPPED, changed.stockVersion()), admin);
        productsService.updateInventory(product.getId(),
            new UpdateInventoryRequest(8L, SaleStatus.STOPPED, stopped.stockVersion()), admin);
        assertThatThrownBy(() -> productsService.updateInventory(product.getId(),
            new UpdateInventoryRequest(12L, SaleStatus.ON_SALE, changed.stockVersion()), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(STOCK_CONFLICT));
        jdbc.update("update product_inventory_adjustments set adjusted_at=? where product_id=?",
            LocalDateTime.of(2026, 1, 1, 0, 0), product.getId());
        Long operatorId = members.findByEmail(admin.getUsername()).orElseThrow().getId();

        mvc.perform(get(path).session(operator).param("size", "1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.totalPages").value(2))
            .andExpect(jsonPath("$.data.items[0].previousStockQuantity").value(8))
            .andExpect(jsonPath("$.data.items[0].newStockQuantity").value(8))
            .andExpect(jsonPath("$.data.items[0].previousSaleStatus").value("ON_SALE"))
            .andExpect(jsonPath("$.data.items[0].newSaleStatus").value("STOPPED"))
            .andExpect(jsonPath("$.data.items[0].operatorId").value(operatorId))
            .andExpect(jsonPath("$.data.items[0].adjustedAt").value("2026-01-01T00:00:00Z"))
            .andExpect(jsonPath("$.data.items[0].email").doesNotExist());
        mvc.perform(get(path).session(operator).param("page", "1").param("size", "1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].previousStockQuantity").value(3))
            .andExpect(jsonPath("$.data.items[0].newStockQuantity").value(8));
        mvc.perform(get("/api/products/" + product.getId())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.operatorId").doesNotExist())
            .andExpect(jsonPath("$.data.history").doesNotExist());
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(get(path).session(operator)).andExpect(status().isForbidden());
    }

    @Test void inventoryAdjustmentAuditFailureRollsBackStockAndRestockEvent() {
        Products product = product(0);
        jdbc.execute("alter table product_inventory_adjustments add constraint ck_inventory_test_reject "
            + "check (product_id <> " + product.getId() + ")");
        try {
            assertThatThrownBy(() -> productsService.updateInventory(product.getId(),
                new UpdateInventoryRequest(5L, SaleStatus.ON_SALE, product.getStockVersion()), admin))
                .hasRootCauseInstanceOf(java.sql.SQLException.class)
                .satisfies(error -> assertThat(error.getMessage()).containsIgnoringCase("ck_inventory_test_reject"));
        } finally {
            jdbc.execute("alter table product_inventory_adjustments drop constraint ck_inventory_test_reject");
        }
        Products unchanged = products.findById(product.getId()).orElseThrow();
        assertThat(unchanged.getStockQuantity()).isZero();
        assertThat(unchanged.getStockVersion()).isEqualTo(product.getStockVersion());
        assertThat(unchanged.getAvailabilityEpoch()).isEqualTo(product.getAvailabilityEpoch());
        assertThat(productsService.inventoryHistory(product.getId(), 0, 20, admin).totalElements()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from product_restock_events where product_id=?",
            Long.class, product.getId())).isZero();
        productsService.updateInventory(product.getId(),
            new UpdateInventoryRequest(5L, SaleStatus.ON_SALE, unchanged.getStockVersion()), admin);
        assertThat(productsService.inventoryHistory(product.getId(), 0, 20, admin).totalElements()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from product_restock_events where product_id=?",
            Long.class, product.getId())).isEqualTo(1L);
    }

    @Test void concurrentInventoryAdjustmentsWithSameVersionLeaveOnlyOneHistoryEntry() throws Exception {
        Products product = product(2);
        var successful = new AtomicInteger();
        parallel(() -> tryAdjustment(product, 8, successful), () -> tryAdjustment(product, 9, successful));
        assertThat(successful.get()).isEqualTo(1);
        var history = productsService.inventoryHistory(product.getId(), 0, 20, admin);
        assertThat(history.totalElements()).isEqualTo(1);
        assertThat(history.items().get(0).previousStockQuantity()).isEqualTo(2);
        assertThat(history.items().get(0).newStockQuantity())
            .isEqualTo(products.findById(product.getId()).orElseThrow().getStockQuantity());
    }

    private void tryAdjustment(Products product, long quantity, AtomicInteger successful) {
        try {
            productsService.updateInventory(product.getId(),
                new UpdateInventoryRequest(quantity, SaleStatus.ON_SALE, product.getStockVersion()), admin);
            successful.incrementAndGet();
        } catch (NanacocoaException e) {
            assertThat(e.getErrorCode()).isEqualTo(STOCK_CONFLICT);
        }
    }

    @Test void newProductsAreStoppedWithoutInventedStock() {
        Products product = products.saveAndFlush(Products.builder().name("new-"+UUID.randomUUID()).price(1L).summary("요약").detailTitle("상세").description("설명").build());
        stock(product, 0, 0); assertThat(product.getAvailability()).isEqualTo("STOPPED");
    }
    @Test
    void orderHistoryPaginatesInStableOrderAndReturnsOnlyTheOwnersSummaries() throws Exception {
        MockHttpSession buyerSession = session(buyer);
        mvc.perform(get("/api/orders").session(buyerSession)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.orders").isEmpty()).andExpect(jsonPath("$.data.hasNext").value(false));
        Products cocoa = product(25);
        Products second = product(1);
        for (int count = 0; count < 20; count++) {
            order(cocoa, 1);
        }
        var newest = submitNewOrder(request(List.of(
            new OrderItemRequest(second.getId(), 1), new OrderItemRequest(cocoa.getId(), 1))), buyer);
        var owner = members.findByEmail(buyer.getUsername()).orElseThrow();
        jdbc.update("update orders set created_at = ? where member_id = ?",
            LocalDateTime.of(2026, 1, 1, 12, 0), owner.getId());
        orderService.cancelUnpaid(newest.getOrderId(), buyer);
        submitNewOrder(request(List.of(new OrderItemRequest(cocoa.getId(), 1))), admin);

        mvc.perform(get("/api/orders").session(buyerSession)).andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.page").value(0)).andExpect(jsonPath("$.data.hasNext").value(true))
            .andExpect(jsonPath("$.data.orders.length()").value(20))
            .andExpect(jsonPath("$.data.orders[0].orderId").value(newest.getOrderId()))
            .andExpect(jsonPath("$.data.orders[0].productName").value(second.getName()))
            .andExpect(jsonPath("$.data.orders[0].status").value("CANCELED"))
            .andExpect(jsonPath("$.data.orders[0].totalAmount").value(82000))
            .andExpect(jsonPath("$.data.orders[0].phoneNumber").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.data.orders[0].shippingAddress").doesNotHaveJsonPath());
        mvc.perform(get("/api/orders").param("page", "1").session(buyerSession)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.page").value(1)).andExpect(jsonPath("$.data.hasNext").value(false))
            .andExpect(jsonPath("$.data.orders.length()").value(1))
            .andExpect(jsonPath("$.data.orders[0].status").value("CREATED"));
        for (String page : List.of("2", "2147483647")) {
            mvc.perform(get("/api/orders").param("page", page).session(buyerSession)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orders").isEmpty());
        }
        for (String page : List.of("-1", "bad", "", "2147483648")) {
            mvc.perform(get("/api/orders").param("page", page).session(buyerSession)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void orderHistoryProtectsDetailsAndReadsStoredPurchaseInformation() throws Exception {
        Products cocoa = product(2);
        var purchased = order(cocoa, 2);
        String path = "/api/orders/" + purchased.getOrderId();
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        String missing = mvc.perform(get("/api/orders/nonexistent").session(session(admin)))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(NOT_FOUND_ORDER.getCode()))
            .andReturn().getResponse().getContentAsString();
        mvc.perform(get(path).session(session(admin))).andExpect(status().isNotFound())
            .andExpect(content().string(missing));

        jdbc.update("update products set name = ?, price = ? where id = ?", "바뀐 이름", 555L, cocoa.getId());
        jdbc.update("update members set address = ? where email = ?", "바뀐 주소", buyer.getUsername());
        mvc.perform(get(path).session(session(buyer))).andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.shippingAddress").value("테스트 배송지"))
            .andExpect(jsonPath("$.data.items[0].productName").value(cocoa.getName()))
            .andExpect(jsonPath("$.data.items[0].unitPrice").value(41000))
            .andExpect(jsonPath("$.data.items[0].quantity").value(2))
            .andExpect(jsonPath("$.data.items[0].lineAmount").value(82000))
            .andExpect(jsonPath("$.data.paymentResult").value("UNPAID"));

        jdbc.update("update orders set phone_number = '', shipping_address = '', stock_state = 'LEGACY' where order_id = ?",
            purchased.getOrderId());
        mvc.perform(get(path).session(session(buyer))).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.phoneNumber").value(""))
            .andExpect(jsonPath("$.data.shippingAddress").value(""));
    }

    @Test
    void orderHistoryDistinguishesApprovalFailureCompensationAndCustomerCancellation() throws Exception {
        Products cocoa = product(3);
        var purchased = order(cocoa, 1);
        MockHttpSession buyerSession = session(buyer);

        var first = approval(purchased);
        expectOrderPaymentResult(purchased, buyerSession, "PENDING");
        payments.failApproval(first.paymentId(), "DECLINED", "테스트 제공자 오류");
        expectOrderPaymentResult(purchased, buyerSession, "FAILED");

        var second = approval(purchased);
        expectOrderPaymentResult(purchased, buyerSession, "PENDING");
        payments.completeApproval(second.paymentId(), response(second, "DONE"));
        expectOrderPaymentResult(purchased, buyerSession, "PAID");
        var cancellation = payments.prepareCancellation(
            second.paymentId(), "테스트", UUID.randomUUID().toString(), "cancel-fingerprint", buyer.getUsername());
        expectOrderPaymentResult(purchased, buyerSession, "CANCELLATION_PENDING");
        payments.completeCancellation(cancellation.cancellationId(), response(second, "CANCELED"));
        expectOrderPaymentResult(purchased, buyerSession, "PAYMENT_CANCELED");

        var compensated = order(cocoa, 1);
        var payment = approval(compensated);
        payments.requestCompensation(payment.paymentId(), "ERROR", "테스트 보상");
        expectOrderPaymentResult(compensated, buyerSession, "PENDING");
        payments.completeCompensation(payment.paymentId(), response(payment, "CANCELED"));
        expectOrderPaymentResult(compensated, buyerSession, "FAILED");
        orderService.cancelUnpaid(compensated.getOrderId(), buyer);
        expectOrderPaymentResult(compensated, buyerSession, "ORDER_CANCELED");

        org.mockito.Mockito.verifyNoInteractions(tossPaymentsClient);
    }

    @Test
    void paymentApprovalResumesWithNewSessionAndCallsProviderOnce() throws Exception {
        var member = members.saveAndFlush(Member.builder().email("checkout-session@example.test")
                .name("결제 테스트").password(passwordEncoder.encode("fixture-password")).build());
        buyer = new UserDetailsImpl(member.getId(), member.getEmail(), member.getAuthenticationGeneration());
        var product = product(1);
        var order = order(product, 1);
        var request = new ConfirmPaymentRequest("fixture-payment", order.getOrderId(), order.getTotalAmount());
        var endpoint = "/api/payments/confirm";
        var idempotencyKey = UUID.randomUUID().toString();
        var body = json.writeValueAsString(request);

        mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Idempotency-Key", idempotencyKey))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post(endpoint).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Idempotency-Key", idempotencyKey))
            .andExpect(status().isUnauthorized());
        stock(product, 0, 1);
        verifyNoInteractions(tossPaymentsClient);

        var result = mvc.perform(post("/api/auth/login").with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"checkout-session@example.test","password":"fixture-password"}
                    """))
            .andExpect(status().isOk()).andReturn();
        var renewed = (MockHttpSession) result.getRequest().getSession(false);

        when(tossPaymentsClient.confirm(eq(request.getPaymentKey()), eq(order.getOrderId()),
                eq(order.getTotalAmount()), anyString()))
            .thenReturn(new TossPaymentResponse(request.getPaymentKey(), order.getOrderId(),
                order.getTotalAmount(), "DONE", "카드", OffsetDateTime.now(), List.of()));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(endpoint).session(renewed).with(csrf(mvc))
                    .contentType(MediaType.APPLICATION_JSON).content(body).header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("SUCCESS"));
        }
        verify(tossPaymentsClient).confirm(eq(request.getPaymentKey()), eq(order.getOrderId()),
            eq(order.getTotalAmount()), anyString());
        stock(product, 0, 0);
        assertThat(orders.findByOrderId(order.getOrderId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void shippingHttpLifecyclePreservesHistoryAndProtectsOrderData() throws Exception {
        var order = order(product(1), 1);
        var work = approval(order);
        payments.completeApproval(work.paymentId(), response(work, "DONE"));
        String collection = "/api/admin/shipping/orders";
        String endpoint = collection + "/" + order.getOrderId();
        var operatorSession = session(admin);

        mvc.perform(get(collection).param("orderNumber", order.getOrderId()).session(operatorSession))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.orders[0].shippingStatus").value("PREPARING"))
            .andExpect(jsonPath("$.data.orders[0].shippingAddress").doesNotHaveJsonPath());
        mvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
        mvc.perform(get(endpoint).session(session(buyer))).andExpect(status().isForbidden());
        mvc.perform(get(endpoint).session(operatorSession)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.actions[0]").value("SHIP"));

        var ship = shippingChange(Action.SHIP, 0L, "0000000123");
        String body = json.writeValueAsString(ship);
        mvc.perform(post(endpoint).with(csrf(mvc)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(endpoint).session(operatorSession).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post(endpoint).session(operatorSession).header("X-CSRF-TOKEN", "wrong")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());
        mvc.perform(post(endpoint).session(operatorSession).with(csrf(mvc))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(shippingChange(Action.SHIP, 0L, "invalid"))))
            .andExpect(status().isBadRequest());
        for (int retry = 0; retry < 2; retry++) {
            mvc.perform(post(endpoint).session(operatorSession).with(csrf(mvc))
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tracking.status").value("SHIPPED"))
                .andExpect(jsonPath("$.data.history.length()").value(1));
        }

        mvc.perform(post(endpoint).session(session(buyer)).with(csrf(mvc))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("AUTH_02"));

        var original = shipping.get(order.getOrderId(), admin).tracking().shippedAt();
        var reusedKey = new ShippingChangeRequest(Action.SHIP, ship.requestKey(), 0L, "test",
            "0000000987", "다른 입력", null, null);
        assertThatThrownBy(() -> shipping.change(order.getOrderId(), reusedKey, admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(IDEMPOTENCY_KEY_REUSED));
        var auditInsertFailure = new ShippingChangeRequest(Action.CORRECT_TRACKING, UUID.randomUUID(), 1L, "test",
            "0000000987", "x".repeat(501), null, null);
        assertThatThrownBy(() -> shipping.change(order.getOrderId(), auditInsertFailure, admin))
            .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        var afterRollback = shipping.get(order.getOrderId(), admin);
        assertThat(afterRollback.tracking().trackingNumber()).isEqualTo("0000000123");
        assertThat(afterRollback.history()).hasSize(1);
        assertThat(afterRollback.revision()).isEqualTo(1);
        shipping.change(order.getOrderId(), shippingChange(Action.CORRECT_TRACKING, 1L, "0000000456"), admin);
        assertThatThrownBy(() -> shipping.change(order.getOrderId(), shippingChange(Action.DELIVER, 1L, null), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SHIPPING_CONFLICT));
        var delivered = shipping.change(order.getOrderId(), shippingChange(Action.DELIVER, 2L, null), admin);
        assertThat(delivered.tracking().shippedAt()).isEqualTo(original);
        assertThat(delivered.history().get(1).previousTracking()).isEqualTo("0000000123");

        mvc.perform(get("/api/orders/" + order.getOrderId()).session(session(buyer)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.shipping.status").value("DELIVERED"))
            .andExpect(jsonPath("$.data.shipping.trackingNumber").value("0000000456"))
            .andExpect(jsonPath("$.data.shipping.trackingUrl").value("https://carrier.example.test/track/0000000456"))
            .andExpect(jsonPath("$.data.shipping.history").doesNotHaveJsonPath());
        mvc.perform(get("/api/orders/" + order.getOrderId()).session(operatorSession)).andExpect(status().isNotFound());
        jdbc.update("update members set is_admin = false where email = ?", admin.getUsername());
        mvc.perform(get(endpoint).session(operatorSession)).andExpect(status().isForbidden());
    }

    @Test
    void shippingAndCancellationRaceAndPendingRecoveryHaveOneWinner() throws Exception {
        var order = order(product(1), 1);
        var work = approval(order);
        payments.completeApproval(work.paymentId(), response(work, "DONE"));
        var succeeded = new AtomicInteger();
        parallel(() -> {
            try {
                shipping.change(order.getOrderId(), shippingChange(Action.SHIP, 0L, "0000000123"), admin);
                succeeded.incrementAndGet();
            } catch (NanacocoaException expected) {
                assertThat(expected.getErrorCode()).isEqualTo(SHIPPING_CONFLICT);
            }
        }, () -> {
            try {
                payments.prepareCancellation(work.paymentId(), "취소", "race-" + UUID.randomUUID(), "fp", buyer.getUsername());
                succeeded.incrementAndGet();
            } catch (NanacocoaException expected) {
                assertThat(expected.getErrorCode()).isEqualTo(SHIPPING_CANCEL_BLOCKED);
            }
        });
        assertThat(succeeded.get()).isEqualTo(1);

        var second = order(product(1), 1);
        var secondPayment = approval(second);
        assertThatThrownBy(() -> shipping.change(second.getOrderId(), shippingChange(Action.SHIP, 0L, "0000000123"), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SHIPPING_CONFLICT));
        payments.completeApproval(secondPayment.paymentId(), response(secondPayment, "DONE"));
        String key = "pending-" + UUID.randomUUID();
        var cancellation = payments.prepareCancellation(secondPayment.paymentId(), "취소", key, "fp", buyer.getUsername());
        payments.recordUncertainCancellation(cancellation.cancellationId(), "TIMEOUT", "결과 확인 중");
        assertThat(shipping.get(second.getOrderId(), admin).tracking().status()).isEqualTo(ShippingStatus.ON_HOLD);
        assertThatThrownBy(() -> shipping.change(second.getOrderId(), shippingChange(Action.SHIP, 0L, "0000000123"), admin))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SHIPPING_CONFLICT));
        assertThat(payments.prepareCancellation(secondPayment.paymentId(), "취소", key, "fp", buyer.getUsername()).cancellationId())
            .isEqualTo(cancellation.cancellationId());
        payments.failCancellation(cancellation.cancellationId(), "DECLINED", "확정 실패");
        shipping.change(second.getOrderId(), shippingChange(Action.SHIP, 0L, "0000000123"), admin);
        assertThatThrownBy(() -> payments.prepareCancellation(secondPayment.paymentId(), "취소", key + "-new", "fp", buyer.getUsername()))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SHIPPING_CANCEL_BLOCKED));
    }

    @Test
    void oldOrdersRequireVerifiedShippingEvidence() {
        var order = order(product(1), 1);
        var work = approval(order);
        payments.completeApproval(work.paymentId(), response(work, "DONE"));
        jdbc.update("update orders set legacy_shipping_review = true where order_id = ?", order.getOrderId());
        var held = shipping.get(order.getOrderId(), admin);
        assertThat(held.tracking().status()).isEqualTo(ShippingStatus.ON_HOLD);
        assertThat(held.history()).isEmpty();
        String key = "legacy-" + UUID.randomUUID();
        assertThatThrownBy(() -> payments.prepareCancellation(work.paymentId(), "취소", key, "fp", buyer.getUsername()))
            .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(SHIPPING_CANCEL_BLOCKED));
        var verified = shipping.change(order.getOrderId(), shippingChange(Action.VERIFY_UNSHIPPED, 0L, null), admin);
        assertThat(verified.tracking().status()).isEqualTo(ShippingStatus.PREPARING);
        assertThat(verified.tracking().shippedAt()).isNull();
        assertThat(payments.prepareCancellation(work.paymentId(), "취소", key, "fp", buyer.getUsername()).cancellationId())
            .isNotNull();

        var imported = order(product(1), 1);
        var importedPayment = approval(imported);
        payments.completeApproval(importedPayment.paymentId(), response(importedPayment, "DONE"));
        jdbc.update("update orders set legacy_shipping_review = true where order_id = ?", imported.getOrderId());
        LocalDateTime shippedAt = LocalDateTime.now().minusDays(2).withNano(0);
        LocalDateTime deliveredAt = shippedAt.plusDays(1);
        var confirmed = shipping.change(imported.getOrderId(), new ShippingChangeRequest(Action.IMPORT_DELIVERED,
            UUID.randomUUID(), 0L, "test", "0000000321", "기존 송장 대조", shippedAt, deliveredAt), admin);
        assertThat(confirmed.tracking().shippedAt()).isEqualTo(shippedAt);
        assertThat(confirmed.tracking().deliveredAt()).isEqualTo(deliveredAt);
        assertThat(confirmed.tracking().status()).isEqualTo(ShippingStatus.DELIVERED);
    }

    private ShippingChangeRequest shippingChange(Action action, long revision, String tracking) {
        return new ShippingChangeRequest(action, UUID.randomUUID(), revision, tracking == null ? null : "test",
            tracking, "운영 기록 확인", null, null);
    }

    private void expectOrderPaymentResult(OrderResponse order, MockHttpSession session, String result) throws Exception {
        mvc.perform(get("/api/orders/" + order.getOrderId()).session(session)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.paymentResult").value(result))
            .andExpect(jsonPath("$.data.paymentKey").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.data.approvalIdempotencyKey").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.data.failureMessage").doesNotHaveJsonPath());
    }

    MockHttpSession session(UserDetailsImpl identity) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(identity, null, identity.getAuthorities()));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context); return session;
    }
    void parallel(Runnable first, Runnable second) throws Exception {
        var executor = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Runnable task : List.of(first, second)) futures.add(executor.submit(() -> {
                try { start.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); } task.run();
            }));
            start.countDown(); for (var future : futures) future.get(30, TimeUnit.SECONDS);
        } finally { executor.shutdownNow(); }
    }
}
