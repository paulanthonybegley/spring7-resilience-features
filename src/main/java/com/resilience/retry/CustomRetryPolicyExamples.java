package com.resilience.retry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.retry.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.BackOffExecution;
import org.springframework.util.backoff.FixedBackOff;

import java.time.Duration;

@Component
public class CustomRetryPolicyExamples {

    private static final Logger log = LoggerFactory.getLogger(CustomRetryPolicyExamples.class);

    public static class RateLimitRetryPolicy implements RetryPolicy {

        private final int maxRetries;
        private final BackOff backOff;

        public RateLimitRetryPolicy(int maxRetries, Duration rateLimitWindow) {
            this.maxRetries = maxRetries;
            this.backOff = new FixedBackOff(rateLimitWindow.toMillis(), maxRetries);
        }

        @Override
        public boolean shouldRetry(Throwable throwable) {
            return true;
        }

        @Override
        public BackOff getBackOff() {
            return backOff;
        }
    }

    public String customRateLimitPolicy(int succeedAfter) {
        RetryPolicy policy = new RateLimitRetryPolicy(5, Duration.ofMillis(50));
        RetryTemplate template = new RetryTemplate(policy);
        try {
            return template.execute(new CountingRetryable(succeedAfter, "customRateLimitPolicy"));
        } catch (RetryException e) {
            return "CUSTOM_POLICY_FAILED: " + e.getCause().getMessage();
        }
    }

    public String retryUsingExecute(int succeedAfter) {
        RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(2));
        try {
            return template.execute(new CountingRetryable(succeedAfter, "retryUsingExecute"));
        } catch (RetryException e) {
            return "RETRY_EXCEPTION: retryCount=" + e.getRetryCount()
                    + " cause=" + e.getCause().getMessage();
        }
    }

    public static class CountingRetryable implements Retryable<String> {
        private final int succeedAfter;
        private final String name;
        private int counter = 0;

        public CountingRetryable(int succeedAfter, String name) {
            this.succeedAfter = succeedAfter;
            this.name = name;
        }

        @Override
        public String execute() {
            counter++;
            log.info("{} attempt #{}", name, counter);
            if (counter < succeedAfter) {
                throw new RuntimeException("Attempt " + counter + " failed");
            }
            return name + "-completed-on-attempt-" + counter;
        }

        @Override
        public String getName() {
            return name;
        }
    }
}
