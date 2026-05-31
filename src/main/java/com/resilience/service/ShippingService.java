package com.resilience.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;

import java.util.concurrent.atomic.AtomicInteger;

public class ShippingService {

    private static final Logger log = LoggerFactory.getLogger(ShippingService.class);

    private final AtomicInteger attemptCounter = new AtomicInteger(0);

    @Retryable(
            includes = IllegalStateException.class,
            maxRetries = 4,
            delay = 100,
            multiplier = 2,
            maxDelay = 1000,
            jitter = 10
    )
    public String ship(String orderId) {
        int attempt = attemptCounter.incrementAndGet();
        log.info("ship({}) attempt #{}", orderId, attempt);
        if (attempt <= 3) {
            throw new IllegalStateException("Shipping service unavailable (attempt " + attempt + ")");
        }
        return "SHIPPED-" + orderId;
    }

    public int getAttemptCounter() {
        return attemptCounter.get();
    }

    public void reset() {
        attemptCounter.set(0);
    }
}
