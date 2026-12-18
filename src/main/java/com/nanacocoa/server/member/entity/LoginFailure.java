package com.nanacocoa.server.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "login_failures")
public class LoginFailure {
    private static final Duration WINDOW = Duration.ofMinutes(5);
    private static final int LIMIT = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email_hash", length = 64, nullable = false, unique = true)
    private String emailHash;

    @Column(nullable = false)
    private int failures;

    @Column(name = "expires_at_ms", nullable = false)
    private long expiresAtMs;

    public boolean isLocked(Instant now) {
        return failures >= LIMIT && now.toEpochMilli() < expiresAtMs;
    }

    public void recordFailure(Instant now) {
        if (failures == 0 || now.toEpochMilli() >= expiresAtMs) {
            failures = 0;
            expiresAtMs = now.plus(WINDOW).toEpochMilli();
        }
        failures++;
    }
}
