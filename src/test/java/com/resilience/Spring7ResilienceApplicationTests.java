package com.resilience;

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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class Spring7ResilienceApplicationTests {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private ShippingService shippingService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private ReactiveInventoryService reactiveInventoryService;

    @Autowired
    private AuditService auditService;

    @Autowired
    private RetryTemplateExamples retryTemplateExamples;

    @Autowired
    private RetryPolicyBuilderExamples retryPolicyBuilderExamples;

    @Autowired
    private CustomRetryPolicyExamples customRetryPolicyExamples;

    @Autowired
    private RetryListenerExamples retryListenerExamples;

    @Autowired
    private MethodRetryEventListener eventListener;

    @Test
    void contextLoads() {
    }

    @Test
    void basicRetryableAttemptsMultipleTimes() {
        notificationService.reset();
        assertThatThrownBy(() -> notificationService.sendBasic())
                .isInstanceOf(RuntimeException.class);
        assertThat(notificationService.getAttemptCounter()).isGreaterThan(1);
    }

    @Test
    void configuredRetryableSucceedsAfterRetries() {
        shippingService.reset();
        String result = shippingService.ship("ORD-001");
        assertThat(result).startsWith("SHIPPED-");
        assertThat(shippingService.getAttemptCounter()).isEqualTo(4);
    }

    @Test
    void predicateRetryableSucceedsWhenTransientConditionMet() {
        paymentService.reset();
        String result = paymentService.charge("ACC-123", 99.99);
        assertThat(result).startsWith("TX-");
        assertThat(paymentService.getAttemptCounter()).isEqualTo(5);
    }

    @Test
    void reactiveMonoRetrySucceeds() {
        reactiveInventoryService.reset();
        String result = reactiveInventoryService.checkStockMono("SKU-TEST").block();
        assertThat(result).contains("IN_STOCK:");
        assertThat(reactiveInventoryService.getMonoCounter()).isEqualTo(3);
    }

    @Test
    void reactiveFluxRetrySucceeds() {
        reactiveInventoryService.reset();
        StepVerifier.create(reactiveInventoryService.listWarehouses("US-EAST"))
                .expectNext("WHS-US-EAST-1", "WHS-US-EAST-2")
                .verifyComplete();
        assertThat(reactiveInventoryService.getFluxCounter()).isEqualTo(2);
    }

    @Test
    void concurrencyLimitAllowsAllCallsThrough() throws Exception {
        auditService.reset();
        int threadCount = 8;
        Thread[] threads = new Thread[threadCount];
        for (int i = 0; i < threadCount; i++) {
            int id = i;
            threads[i] = new Thread(() -> {
                try {
                    auditService.logEvent("event-" + id);
                } catch (Exception e) {
                    Thread.currentThread().interrupt();
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) {
            t.join();
        }
        assertThat(auditService.getTotalCalls()).isEqualTo(threadCount);
    }

    @Test
    void retryTemplateDefaultRetry() {
        retryTemplateExamples.resetCounters();
        String result = retryTemplateExamples.defaultRetry();
        assertThat(result).contains("SUCCESS");
        assertThat(retryTemplateExamples.getDefaultExecCounter()).isEqualTo(3);
    }

    @Test
    void retryPolicyBuilderShowsIncludesOnlyIOException() {
        String result = retryPolicyBuilderExamples.retryOnlyIOException();
        assertThat(result).contains("IOException");
    }

    @Test
    void retryPolicyBuilderShowsExcludes() {
        String result = retryPolicyBuilderExamples.retryWithExcludes();
        assertThat(result).contains("NOT_RETRIED");
    }

    @Test
    void customPolicyWithListenerWorks() {
        String result = retryListenerExamples.retryWithListener(5);
        assertThat(result).contains("LISTENER_EXHAUSTED");
    }

    @Test
    void customPolicyWithCompositeListenerWorks() {
        String result = retryListenerExamples.retryWithCompositeListener(5);
        assertThat(result).contains("COMPOSITE_EXHAUSTED");
    }

    @Test
    void customRateLimitPolicyWorks() {
        String result = customRetryPolicyExamples.customRateLimitPolicy(7);
        assertThat(result).contains("CUSTOM_POLICY_FAILED");
    }

    @Test
    void retryUsingExecuteReturnsRetryException() {
        String result = customRetryPolicyExamples.retryUsingExecute(5);
        assertThat(result).contains("RETRY_EXCEPTION");
    }

    @Test
    void retryEventsArePublished() {
        eventListener.reset();
        notificationService.reset();
        assertThatThrownBy(() -> notificationService.sendBasic())
                .isInstanceOf(RuntimeException.class);
        assertThat(eventListener.getEventCount()).isGreaterThan(0);
    }
}
