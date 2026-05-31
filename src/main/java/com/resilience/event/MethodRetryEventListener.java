package com.resilience.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.resilience.retry.MethodRetryEvent;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class MethodRetryEventListener {

    private static final Logger log = LoggerFactory.getLogger(MethodRetryEventListener.class);

    private final List<MethodRetryEvent> events = new ArrayList<>();

    @EventListener
    public void onMethodRetry(MethodRetryEvent event) {
        events.add(event);
        log.warn("RETRY EVENT: method={}, exception={}: {}",
                event.getMethod().getName(),
                event.getFailure().getClass().getSimpleName(),
                event.getFailure().getMessage());
    }

    public int getEventCount() {
        return events.size();
    }

    public List<MethodRetryEvent> getEvents() {
        return List.copyOf(events);
    }

    public void reset() {
        events.clear();
    }
}
