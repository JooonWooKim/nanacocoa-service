package com.nanacocoa.server.member;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nanacocoa.server.member.entity.EmailReceiveConsent;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static com.nanacocoa.server.CsrfRequests.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=never", "spring.jpa.open-in-view=false", "cart.cleanup.initial-delay=1h",
        "payment.reconciliation.enabled=false"})
class LoginFailureIntegrationTest {
    private static final String PASSWORD = "LoginTest123!";
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    @DynamicPropertySource static void database(DynamicPropertyRegistry values) {
        String mysql = System.getenv("LOGIN_TEST_DB_URL");
        if (mysql != null && !mysql.startsWith("jdbc:mysql://127.0.0.1:")) {
            throw new IllegalArgumentException("Loopback test database required");
        }
        values.add("spring.datasource.url", () -> mysql == null
                ? "jdbc:h2:mem:loginFailures;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000" : mysql);
        values.add("spring.datasource.driver-class-name", () -> mysql == null ? "org.h2.Driver" : "com.mysql.cj.jdbc.Driver");
        values.add("spring.datasource.username", () -> mysql == null ? "sa" : "root");
        values.add("spring.datasource.password", () -> "");
    }

    @MockitoBean Clock clock;
    @Autowired MockMvc mvc;
    @Autowired MemberRepository members;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate sql;

    @BeforeEach
    void startClock() {
        when(clock.instant()).thenReturn(START);
    }

    private String register() {
        String email = UUID.randomUUID() + "@example.test";
        members.saveAndFlush(Member.builder().email(email).password(encoder.encode(PASSWORD))
                .name("테스트").address("서울").phoneNumber("010-1111-2222")
                .emailReceiveConsent(EmailReceiveConsent.N).build());
        return email;
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf(mvc)).contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("email", email, "password", password))));
    }

    private byte[] rejected(String email, String password, int status, String code) throws Exception {
        return login(email, password).andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code))
                .andReturn().getResponse().getContentAsByteArray();
    }

    @Test
    void knownAndUnknownShareResponseAndFixedWindowAcrossSessions() throws Exception {
        String known = register();
        String unknown = "missing-" + known;
        for (int i = 0; i < 5; i++) {
            when(clock.instant()).thenReturn(START.plusSeconds(i * 60L));
            String variant = i % 2 == 0 ? known : " " + known.toUpperCase(Locale.ROOT) + " ";
            assertThat(rejected(variant, "wrong", 401, "AUTH_07"))
                    .isEqualTo(rejected("missing-" + variant.strip(), "wrong", 401, "AUTH_07"));
        }
        when(clock.instant()).thenReturn(START.plusSeconds(299));
        assertThat(rejected(known, PASSWORD, 429, "AUTH_06"))
                .isEqualTo(rejected(unknown, PASSWORD, 429, "AUTH_06"));
        login(register(), PASSWORD).andExpect(status().isOk());
        when(clock.instant()).thenReturn(START.plusSeconds(300));
        login(known, PASSWORD).andExpect(status().isOk());
        rejected(unknown, PASSWORD, 401, "AUTH_07");
    }

    @Test
    void successClearsHashedFailureRow() throws Exception {
        String email = register();
        String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(email.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 4; j++) rejected(email, "wrong", 401, "AUTH_07");
            assertThat(sql.queryForObject("select failures from login_failures where email_hash=?", Integer.class, hash))
                    .isEqualTo(4);
            login(" " + email + " ", PASSWORD).andExpect(status().isOk());
            assertThat(sql.queryForObject("select count(*) from login_failures where email_hash=?", Integer.class, hash))
                    .isZero();
        }
    }

    @Test
    void concurrentFirstFailuresSerializeForKnownAndUnknownEmails() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            for (String email : new String[]{register(), UUID.randomUUID() + "@example.test"}) {
                var barrier = new CyclicBarrier(8);
                var requests = new ArrayList<Future<Integer>>();
                for (int i = 0; i < 8; i++) {
                    requests.add(pool.submit(() -> {
                        barrier.await(10, TimeUnit.SECONDS);
                        return login(email, "wrong").andReturn().getResponse().getStatus();
                    }));
                }
                var statuses = new ArrayList<Integer>();
                for (var request : requests) statuses.add(request.get(20, TimeUnit.SECONDS));
                assertThat(statuses).containsExactlyInAnyOrder(401, 401, 401, 401, 401, 429, 429, 429);
                rejected(email, PASSWORD, 429, "AUTH_06");
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
