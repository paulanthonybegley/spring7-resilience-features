package com.resilience.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.ConcurrencyLimit;

import java.util.concurrent.atomic.AtomicInteger;

@ConcurrencyLimit(5)
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AtomicInteger activeCount = new AtomicInteger(0);
    private final AtomicInteger totalCalls = new AtomicInteger(0);

    @ConcurrencyLimit(3)
    public void logEvent(String event) throws InterruptedException {
        int active = activeCount.incrementAndGet();
        totalCalls.incrementAndGet();
        log.info("logEvent({}) active={}", event, active);
        Thread.sleep(50);
        activeCount.decrementAndGet();
    }

    public void logAudit(String entry) {
        int active = activeCount.incrementAndGet();
        totalCalls.incrementAndGet();
        log.info("logAudit({}) active={} (class-level limit=5)", entry, active);
        activeCount.decrementAndGet();
    }

    public int getTotalCalls() {
        return totalCalls.get();
    }

    public void reset() {
        totalCalls.set(0);
    }
}
