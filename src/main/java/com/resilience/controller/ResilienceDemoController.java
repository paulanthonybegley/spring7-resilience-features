package com.resilience.controller;

import com.resilience.event.MethodRetryEventListener;
import com.resilience.retry.CustomRetryPolicyExamples;
import com.resilience.retry.RetryListenerExamples;
import com.resilience.retry.RetryPolicyBuilderExamples;
import com.resilience.retry.RetryTemplateExamples;
import com.resilience.service.AuditService;
import com.resilience.service.InvoiceService;
import com.resilience.service.NotificationService;
import com.resilience.service.PaymentService;
import com.resilience.service.ReactiveInventoryService;
import com.resilience.service.ShippingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/demo")
public class ResilienceDemoController {

    private static final Logger log = LoggerFactory.getLogger(ResilienceDemoController.class);

    private final NotificationService notificationService;
    private final ShippingService shippingService;
    private final PaymentService paymentService;
    private final InvoiceService invoiceService;
    private final ReactiveInventoryService reactiveInventoryService;
    private final AuditService auditService;
    private final RetryTemplateExamples retryTemplateExamples;
    private final RetryPolicyBuilderExamples retryPolicyBuilderExamples;
    private final CustomRetryPolicyExamples customRetryPolicyExamples;
    private final RetryListenerExamples retryListenerExamples;
    private final MethodRetryEventListener eventListener;

    public ResilienceDemoController(
            NotificationService notificationService,
            ShippingService shippingService,
            PaymentService paymentService,
            InvoiceService invoiceService,
            ReactiveInventoryService reactiveInventoryService,
            AuditService auditService,
            RetryTemplateExamples retryTemplateExamples,
            RetryPolicyBuilderExamples retryPolicyBuilderExamples,
            CustomRetryPolicyExamples customRetryPolicyExamples,
            RetryListenerExamples retryListenerExamples,
            MethodRetryEventListener eventListener) {
        this.notificationService = notificationService;
        this.shippingService = shippingService;
        this.paymentService = paymentService;
        this.invoiceService = invoiceService;
        this.reactiveInventoryService = reactiveInventoryService;
        this.auditService = auditService;
        this.retryTemplateExamples = retryTemplateExamples;
        this.retryPolicyBuilderExamples = retryPolicyBuilderExamples;
        this.customRetryPolicyExamples = customRetryPolicyExamples;
        this.retryListenerExamples = retryListenerExamples;
        this.eventListener = eventListener;
    }

    @GetMapping("/retryable/basic")
    public Map<String, Object> demoBasicRetryable() {
        notificationService.reset();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "1. @Retryable (basic)");
        result.put("description", "Default retry: 3 maxRetries, 1s delay, all exceptions");
        try {
            notificationService.sendBasic();
        } catch (RuntimeException e) {
            result.put("outcome", "FAILED after attempts");
        }
        result.put("totalAttempts", notificationService.getAttemptCounter());
        return result;
    }

    @GetMapping("/retryable/configured")
    public Map<String, Object> demoConfiguredRetryable() {
        shippingService.reset();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "2. @Retryable (with includes/maxRetries/delay/multiplier/jitter/maxDelay)");
        result.put("config", "includes=IllegalStateException, maxRetries=4, delay=100ms, multiplier=2, maxDelay=1s, jitter=10ms");
        String outcome = shippingService.ship("ORD-001");
        result.put("outcome", outcome);
        result.put("totalAttempts", shippingService.getAttemptCounter());
        return result;
    }

    @GetMapping("/retryable/predicate")
    public Map<String, Object> demoPredicateRetryable() {
        paymentService.reset();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "3. @Retryable (custom MethodRetryPredicate)");
        result.put("predicate", "TransientFailurePredicate - retries only if message contains 'transient'");
        String outcome = paymentService.charge("ACC-123", 99.99);
        result.put("outcome", outcome);
        result.put("totalAttempts", paymentService.getAttemptCounter());
        return result;
    }

    @GetMapping("/retryable/reactive")
    public Map<String, Object> demoReactiveRetryable() {
        reactiveInventoryService.reset();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "4. @Retryable on reactive methods (Mono/Flux)");
        result.put("description", "@Retryable decorates reactive pipelines with Reactor's retry spec");

        Mono<String> stock = reactiveInventoryService.checkStockMono("SKU-42");
        String stockResult = stock.block();
        result.put("monoResult", stockResult);
        result.put("monoAttempts", reactiveInventoryService.getMonoCounter());

        Flux<String> warehouses = reactiveInventoryService.listWarehouses("US-EAST");
        String whResult = warehouses.collectList().block().toString();
        result.put("fluxResult", whResult);
        result.put("fluxAttempts", reactiveInventoryService.getFluxCounter());

        return result;
    }

    @GetMapping("/concurrency-limit")
    public Map<String, Object> demoConcurrencyLimit() throws Exception {
        auditService.reset();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "5. @ConcurrencyLimit (type-level & method-level)");
        result.put("classLevel", "AuditService @ConcurrencyLimit(5)");
        result.put("methodLevel", "logEvent() @ConcurrencyLimit(3)");
        result.put("description", "logEvent limited to 3 concurrent threads; logAudit uses class-level 5");
        result.put("totalCallsBefore", auditService.getTotalCalls());

        int threadCount = 10;
        Thread[] threads = new Thread[threadCount];
        for (int i = 0; i < threadCount; i++) {
            int id = i;
            threads[i] = new Thread(() -> {
                try {
                    auditService.logEvent("event-" + id);
                } catch (Exception e) {
                    log.warn("Thread {} interrupted", id);
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) {
            t.join();
        }

        result.put("totalCallsAfter", auditService.getTotalCalls());
        return result;
    }

    @GetMapping("/retry-template/basic")
    public Map<String, Object> demoRetryTemplate() {
        retryTemplateExamples.resetCounters();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "6. Programmatic RetryTemplate (default policy)");
        result.put("description", "Default RetryTemplate: maxRetries=3, delay=1s, all exceptions");
        String outcome = retryTemplateExamples.defaultRetry();
        result.put("outcome", outcome);
        result.put("totalAttempts", retryTemplateExamples.getDefaultExecCounter());
        return result;
    }

    @GetMapping("/retry-policy/builder")
    public Map<String, Object> demoRetryPolicyBuilder() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "7. RetryPolicy builder API");

        String onlyIO = retryPolicyBuilderExamples.retryOnlyIOException();
        result.put("includes(IOException)", onlyIO);

        String withExcludes = retryPolicyBuilderExamples.retryWithExcludes();
        result.put("includes(RTE).excludes(IllegalArg)", withExcludes);

        String withPredicate = retryPolicyBuilderExamples.retryWithCustomPredicate();
        result.put("custom predicate (message contains 'retryable')", withPredicate);

        String withBackoff = retryPolicyBuilderExamples.retryWithExponentialBackoff();
        result.put("exponential backoff (50ms-1s)", withBackoff);

        String fixedDelay = retryPolicyBuilderExamples.retryWithFixedDelay();
        result.put("fixed delay + maxRetries", fixedDelay);

        return result;
    }

    @GetMapping("/retry-policy/custom")
    public Map<String, Object> demoCustomRetryPolicy() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "8. Custom RetryPolicy & BackOff strategy");
        result.put("description", "RateLimitRetryPolicy implements RetryPolicy with FixedBackOff");

        String custom = customRetryPolicyExamples.customRateLimitPolicy(4);
        result.put("RateLimitRetryPolicy(maxRetries=5, delay=50ms)", custom);

        String executeStyle = customRetryPolicyExamples.retryUsingExecute(5);
        result.put("RetryTemplate.execute() wrapping RetryException", executeStyle);

        return result;
    }

    @GetMapping("/retry-listener")
    public Map<String, Object> demoRetryListener() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "9. RetryListener with RetryTemplate");
        result.put("description", "Listeners react to beforeRetry/onRetrySuccess/onRetryFailure/onRetryPolicyExhaustion");

        String single = retryListenerExamples.retryWithListener(5);
        result.put("single listener (succeedAfter=5, maxRetries=3)", single);

        String composite = retryListenerExamples.retryWithCompositeListener(5);
        result.put("CompositeRetryListener (logging + metrics)", composite);

        return result;
    }

    @GetMapping("/retry-events")
    public Map<String, Object> demoRetryEvents() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "10. MethodRetryEvent tracking");
        result.put("eventsCaptured", eventListener.getEventCount());
        result.put("eventDetails", eventListener.getEvents().stream()
                .map(e -> e.getMethod().getName() + " -> " + e.getFailure().getClass().getSimpleName())
                .toList());
        return result;
    }

    @GetMapping("/retryable/excludes-demo")
    public Map<String, Object> demoExcludes() {
        invoiceService.reset();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("topic", "2b. includes + excludes + predicate interaction");
        result.put("config", "includes=RTE, excludes=ArithmeticException, predicate=TransientFailurePredicate");
        result.put("description", "ArithmeticException is excluded from retry; predicate also checked after include/exclude");
        try {
            invoiceService.generateInvoice("INV-001");
        } catch (RuntimeException e) {
            result.put("outcome", "EXCLUDED: " + e.getClass().getSimpleName() + " - " + e.getMessage());
        }
        result.put("totalAttempts", invoiceService.getAttemptCounter());
        return result;
    }
}
