package com.resilience.retry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryListener;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.retry.Retryable;
import org.springframework.core.retry.support.CompositeRetryListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RetryListenerExamples {

    private static final Logger log = LoggerFactory.getLogger(RetryListenerExamples.class);

    public String retryWithListener(int succeedAfter) {
        RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(3));

        template.setRetryListener(new RetryListener() {
            @Override
            public void beforeRetry(RetryPolicy policy, Retryable<?> callback) {
                log.info("LISTENER beforeRetry: callback={}", callback.getName());
            }

            @Override
            public void onRetrySuccess(RetryPolicy policy, Retryable<?> callback, Object result) {
                log.info("LISTENER onRetrySuccess: result={}", result);
            }

            @Override
            public void onRetryFailure(RetryPolicy policy, Retryable<?> callback, Throwable error) {
                log.warn("LISTENER onRetryFailure: {}", error.getMessage());
            }

            @Override
            public void onRetryPolicyExhaustion(RetryPolicy policy, Retryable<?> callback, RetryException exception) {
                log.warn("LISTENER onRetryPolicyExhaustion: retryCount={}", exception.getRetryCount());
            }
        });

        try {
            return template.execute(new CustomRetryPolicyExamples.CountingRetryable(succeedAfter, "retryWithListener"));
        } catch (RetryException e) {
            return "LISTENER_EXHAUSTED: " + e.getCause().getMessage();
        }
    }

    public String retryWithCompositeListener(int succeedAfter) {
        RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(3));

        RetryListener loggingListener = new RetryListener() {
            @Override
            public void beforeRetry(RetryPolicy policy, Retryable<?> callback) {
                log.info("COMPOSITE[logging] retry callback={}", callback.getName());
            }

            @Override
            public void onRetryPolicyExhaustion(RetryPolicy policy, Retryable<?> callback, RetryException exception) {
                log.warn("COMPOSITE[logging] exhausted");
            }
        };

        RetryListener metricsListener = new RetryListener() {
            @Override
            public void beforeRetry(RetryPolicy policy, Retryable<?> callback) {
                log.info("COMPOSITE[metrics] tracking: {}", callback.getName());
            }
        };

        template.setRetryListener(new CompositeRetryListener(List.of(loggingListener, metricsListener)));

        try {
            return template.execute(new CustomRetryPolicyExamples.CountingRetryable(succeedAfter, "retryWithCompositeListener"));
        } catch (RetryException e) {
            return "COMPOSITE_EXHAUSTED: " + e.getCause().getMessage();
        }
    }
}
