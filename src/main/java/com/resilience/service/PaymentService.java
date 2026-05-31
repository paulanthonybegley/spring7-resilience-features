package com.resilience.service;

import com.resilience.service.predicate.TransientFailurePredicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;

import java.util.concurrent.atomic.AtomicInteger;

public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final AtomicInteger attemptCounter = new AtomicInteger(0);

    @Retryable(
            maxRetries = 5,
            delay = 200,
            multiplier = 1.5,
            predicate = TransientFailurePredicate.class
    )
    public String charge(String accountId, double amount) {
        int attempt = attemptCounter.incrementAndGet();
        log.info("charge({}, {}) attempt #{}", accountId, amount, attempt);
        if (attempt <= 4) {
            throw new RuntimeException("transient: gateway timeout");
        }
        return "TX-" + accountId + "-" + System.currentTimeMillis();
    }

    public int getAttemptCounter() {
        return attemptCounter.get();
    }

    public void reset() {
        attemptCounter.set(0);
    }
}
