package com.resilience.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;

public class ReactiveInventoryService {

    private static final Logger log = LoggerFactory.getLogger(ReactiveInventoryService.class);

    private final AtomicInteger monoCounter = new AtomicInteger(0);
    private final AtomicInteger fluxCounter = new AtomicInteger(0);

    @Retryable(maxRetries = 3, delay = 50)
    public Mono<String> checkStockMono(String sku) {
        return Mono.defer(() -> {
            int attempt = monoCounter.incrementAndGet();
            log.info("checkStockMono({}) attempt #{}", sku, attempt);
            if (attempt <= 2) {
                return Mono.error(new RuntimeException("Inventory DB timeout"));
            }
            return Mono.just("IN_STOCK:" + sku);
        });
    }

    @Retryable(maxRetries = 2, delay = 30)
    public Flux<String> listWarehouses(String region) {
        return Flux.defer(() -> {
            int attempt = fluxCounter.incrementAndGet();
            log.info("listWarehouses({}) attempt #{}", region, attempt);
            if (attempt <= 1) {
                return Flux.error(new RuntimeException("Warehouse service unavailable"));
            }
            return Flux.just("WHS-" + region + "-1", "WHS-" + region + "-2");
        });
    }

    public int getMonoCounter() {
        return monoCounter.get();
    }

    public int getFluxCounter() {
        return fluxCounter.get();
    }

    public void reset() {
        monoCounter.set(0);
        fluxCounter.set(0);
    }
}
