package com.resilience.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;

public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private int attemptCounter;

    @Retryable
    public void sendBasic() {
        attemptCounter++;
        log.info("sendBasic attempt #{}", attemptCounter);
        throw new RuntimeException("SMTP server timeout");
    }

    public int getAttemptCounter() {
        return attemptCounter;
    }

    public void reset() {
        attemptCounter = 0;
    }
}
