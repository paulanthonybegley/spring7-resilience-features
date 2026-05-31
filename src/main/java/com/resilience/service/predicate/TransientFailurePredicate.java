package com.resilience.service.predicate;

import org.springframework.resilience.retry.MethodRetryPredicate;

import java.lang.reflect.Method;

public class TransientFailurePredicate implements MethodRetryPredicate {

    @Override
    public boolean shouldRetry(Method method, Throwable throwable) {
        String message = throwable.getMessage();
        return message != null && message.contains("transient");
    }
}
