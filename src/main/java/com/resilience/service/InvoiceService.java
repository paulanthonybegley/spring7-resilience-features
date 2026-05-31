package com.resilience.service;

import com.resilience.service.predicate.TransientFailurePredicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;

import java.util.concurrent.atomic.AtomicInteger;

public class InvoiceService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

    private final AtomicInteger attemptCounter = new AtomicInteger(0);

    @Retryable(
            includes = RuntimeException.class,
            excludes = ArithmeticException.class,
            maxRetries = 2,
            delay = 50,
            predicate = TransientFailurePredicate.class
    )
    public String generateInvoice(String orderId) {
        int attempt = attemptCounter.incrementAndGet();
        log.info("generateInvoice({}) attempt #{}", orderId, attempt);
        if (attempt == 1) {
            // First attempt: RuntimeException with "transient" → matches includes + predicate → RETRIED
            throw new RuntimeException("transient: DB unavailable");
        }
        // Second attempt: ArithmeticException → matches includes (RTE parent) BUT excluded → NO RETRY
        throw new ArithmeticException("division by zero (excluded)");
    }

    public int getAttemptCounter() {
        return attemptCounter.get();
    }

    public void reset() {
        attemptCounter.set(0);
    }
}
