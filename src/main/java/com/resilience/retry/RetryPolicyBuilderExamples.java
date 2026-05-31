package com.resilience.retry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.retry.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.ExponentialBackOff;

import java.io.IOException;
import java.time.Duration;

@Component
public class RetryPolicyBuilderExamples {

    private static final Logger log = LoggerFactory.getLogger(RetryPolicyBuilderExamples.class);

    public String retryOnlyIOException() {
        RetryPolicy policy = RetryPolicy.builder()
                .includes(IOException.class)
                .build();

        RetryTemplate template = new RetryTemplate(policy);
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() throws Throwable {
                    log.info("retryOnlyIOException executing");
                    throw new IOException("Connection reset");
                }

                @Override
                public String getName() {
                    return "retryOnlyIOException";
                }
            });
        } catch (RetryException e) {
            return "ExceptionType: " + e.getCause().getClass().getSimpleName() + " - " + e.getCause().getMessage();
        }
    }

    public String retryWithExcludes() {
        RetryPolicy policy = RetryPolicy.builder()
                .includes(RuntimeException.class)
                .excludes(IllegalArgumentException.class)
                .build();

        RetryTemplate template = new RetryTemplate(policy);
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() {
                    log.info("retryWithExcludes executing");
                    throw new IllegalArgumentException("Bad argument - not retried");
                }

                @Override
                public String getName() {
                    return "retryWithExcludes";
                }
            });
        } catch (RetryException e) {
            return "NOT_RETRIED: " + e.getCause().getMessage();
        }
    }

    public String retryWithCustomPredicate() {
        RetryPolicy policy = RetryPolicy.builder()
                .predicate(t -> {
                    String msg = t.getMessage();
                    return msg != null && msg.contains("retryable");
                })
                .build();

        RetryTemplate template = new RetryTemplate(policy);
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() {
                    log.info("retryWithCustomPredicate executing");
                    throw new RuntimeException("this is retryable: DB timeout");
                }

                @Override
                public String getName() {
                    return "retryWithCustomPredicate";
                }
            });
        } catch (RetryException e) {
            return "PREDICATE_EXHAUSTED: " + e.getCause().getMessage();
        }
    }

    public String retryWithExponentialBackoff() {
        ExponentialBackOff backOff = new ExponentialBackOff(Duration.ofMillis(50).toMillis(), 2.0);
        backOff.setMaxInterval(Duration.ofSeconds(1).toMillis());

        RetryPolicy policy = RetryPolicy.builder()
                .backOff(backOff)
                .build();

        RetryTemplate template = new RetryTemplate(policy);
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() {
                    log.info("retryWithExponentialBackoff executing");
                    throw new RuntimeException("Backoff demo failure");
                }

                @Override
                public String getName() {
                    return "retryWithExponentialBackoff";
                }
            });
        } catch (RetryException e) {
            return "BACKOFF_EXHAUSTED: " + e.getCause().getMessage();
        }
    }

    public String retryWithFixedDelay() {
        RetryPolicy policy = RetryPolicy.builder()
                .delay(Duration.ofMillis(10))
                .maxRetries(2)
                .build();

        RetryTemplate template = new RetryTemplate(policy);
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() {
                    log.info("retryWithFixedDelay executing");
                    throw new RuntimeException("Fixed delay failure");
                }

                @Override
                public String getName() {
                    return "retryWithFixedDelay";
                }
            });
        } catch (RetryException e) {
            return "FIXED_DELAY_EXHAUSTED: " + e.getCause().getMessage();
        }
    }
}
