package com.nanacocoa.server.payment.service;

import com.nanacocoa.server.common.observability.IncidentTrace.Result;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
class PaymentRecoveryMetrics {
    private static final Logger log = LoggerFactory.getLogger(PaymentRecoveryMetrics.class);
    private static final String NAME = "nanacocoa.payment.recovery";

    enum Kind { APPROVAL_VERIFICATION, APPROVAL_COMPENSATION, CANCELLATION }

    private final MeterRegistry registry;

    PaymentRecoveryMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    Result record(Kind kind, boolean manual, Supplier<Result> attempt) {
        long started = System.nanoTime();
        Result result = Result.INTERNAL_ERROR;
        try {
            result = attempt.get();
            return result;
        } finally {
            recordDuration(kind, manual, result, System.nanoTime() - started);
        }
    }

    private void recordDuration(Kind kind, boolean manual, Result result, long elapsedNanos) {
        try {
            registry.timer(NAME, "kind", kind.name(), "source", manual ? "MANUAL" : "AUTOMATIC",
                    "result", result.name()).record(elapsedNanos, TimeUnit.NANOSECONDS);
        } catch (RuntimeException exception) {
            log.warn("Payment recovery metric could not be recorded");
        }
    }
}
