package com.resilience.retry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.retry.Retryable;
import org.springframework.stereotype.Component;

@Component
public class RetryTemplateExamples {

    private static final Logger log = LoggerFactory.getLogger(RetryTemplateExamples.class);

    private int defaultExecCounter = 0;
    private int customExecCounter = 0;

    public String defaultRetry() {
        RetryTemplate template = new RetryTemplate();
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() {
                    defaultExecCounter++;
                    log.info("defaultRetry attempt #{}", defaultExecCounter);
                    if (defaultExecCounter <= 2) {
                        throw new RuntimeException("Service temporarily unavailable");
                    }
                    return "SUCCESS-after-" + defaultExecCounter + "-attempts";
                }

                @Override
                public String getName() {
                    return "defaultRetry";
                }
            });
        } catch (RetryException e) {
            return "FAILED: " + e.getCause().getMessage();
        }
    }

    public String retryWithMaxRetries(int maxRetries) {
        RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(maxRetries));
        try {
            return template.execute(new Retryable<String>() {
                @Override
                public String execute() {
                    customExecCounter++;
                    log.info("retryWithMaxRetries({}) attempt #{}", maxRetries, customExecCounter);
                    if (customExecCounter <= maxRetries) {
                        throw new RuntimeException("Not ready yet");
                    }
                    return "OK-after-" + customExecCounter;
                }

                @Override
                public String getName() {
                    return "retryWithMaxRetries";
                }
            });
        } catch (RetryException e) {
            return "EXHAUSTED: " + e.getCause().getMessage();
        }
    }

    public int getDefaultExecCounter() {
        return defaultExecCounter;
    }

    public int getCustomExecCounter() {
        return customExecCounter;
    }

    public void resetCounters() {
        defaultExecCounter = 0;
        customExecCounter = 0;
    }
}
