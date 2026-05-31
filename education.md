# Core Resilience Features in Spring Framework 7

A progressive educational guide covering all 10 resilience topics demonstrated in this project.

---

## Table of Contents

1. [@Retryable (Basic)](#1-retryable-basic)
2. [@Retryable (Configured)](#2-retryable-configured)
3. [@Retryable with MethodRetryPredicate](#3-retryable-with-methodretrypredicate)
4. [Reactive @Retryable (Mono/Flux)](#4-reactive-retryable-monoflux)
5. [@ConcurrencyLimit](#5-concurrencylimit)
6. [Programmatic RetryTemplate](#6-programmatic-retrytemplate)
7. [RetryPolicy Builder API](#7-retrypolicy-builder-api)
8. [Custom RetryPolicy & BackOff](#8-custom-retrypolicy--backoff)
9. [RetryListener](#9-retrylistener)
10. [MethodRetryEvent](#10-methodretryevent)
11. [Includes + Excludes + Predicate Interaction](#11-includes--excludes--predicate-interaction)
12. [Package Reference](#12-package-reference)

---

## 1. @Retryable (Basic)

**File:** `src/main/java/com/resilience/service/NotificationService.java`

### Syntax

```java
@Retryable
public void sendBasic() {
    throw new RuntimeException("SMTP server timeout");
}
```

### Semantics

A bare `@Retryable` with no attributes uses sensible defaults:
- **maxRetries:** 3 (meaning 3 retries = 4 total attempts, counting the original)
- **delay:** 1 second between retries
- **includes:** all `Throwable` types (every exception triggers a retry)
- **No jitter, no multiplier, no predicate**

When the annotated method throws an exception matching the includes set, the framework:
1. Catches the exception
2. Checks if retry count < maxRetries
3. Waits for the configured delay
4. Re-invokes the method via the proxy

After exhaustion of all retries, the original exception propagates to the caller.

### Philosophy

The annotation-driven approach is **declarative resilience**. You express *what* you want (method should be retryable) without specifying *how* (the framework handles the mechanics). This is the hallmark of Spring's programming model — convention over configuration, with sensible defaults that work for most cases.

---

## 2. @Retryable (Configured)

**File:** `src/main/java/com/resilience/service/ShippingService.java`

### Syntax

```java
@Retryable(
    includes = IllegalStateException.class,
    maxRetries = 4,
    delay = 100,
    multiplier = 2,
    maxDelay = 1000,
    jitter = 10
)
public String ship(String orderId) { ... }
```

### Semantics

Each attribute fine-tunes the retry behavior:

| Attribute | Purpose | In this example |
|-----------|---------|-----------------|
| `includes` | Only retry on these exceptions | `IllegalStateException` |
| `maxRetries` | How many times to retry | 4 retries → 5 total attempts |
| `delay` | Base delay between retries (ms) | 100ms initial delay |
| `multiplier` | Exponential backoff factor | 2× each retry (100, 200, 400, 800ms) |
| `maxDelay` | Ceiling for multiplied delay | 1000ms cap |
| `jitter` | Random +/- jitter (ms) | ±10ms to prevent thundering herd |

**Delay calculation with multiplier and jitter:**
```
delay_N = min(baseDelay × multiplier^(N-1), maxDelay) + random(-jitter, +jitter)
```

So the delays in this example are approximately:
- Retry 1: ~100ms (±10)
- Retry 2: ~200ms (±10)
- Retry 3: ~400ms (±10)
- Retry 4: ~800ms (±10)
- (Retry 5 would be 1000ms due to maxDelay)

### Philosophy

Configurable retry acknowledges that **different operations have different failure profiles**. A network call might need short, aggressive retries, while a database write might need longer delays. The `includes` attribute is particularly important — retrying an `IllegalArgumentException` is likely pointless, while retrying an `IOException` may resolve the issue.

---

## 3. @Retryable with MethodRetryPredicate

**Files:** `src/main/java/com/resilience/service/PaymentService.java`, `src/main/java/com/resilience/service/predicate/TransientFailurePredicate.java`

### Syntax

```java
// Annotation usage
@Retryable(
    maxRetries = 5,
    delay = 200,
    multiplier = 1.5,
    predicate = TransientFailurePredicate.class
)
public String charge(String accountId, double amount) { ... }

// Predicate implementation
public class TransientFailurePredicate implements MethodRetryPredicate {
    @Override
    public boolean shouldRetry(Method method, Throwable throwable) {
        String message = throwable.getMessage();
        return message != null && message.contains("transient");
    }
}
```

### Semantics

`MethodRetryPredicate` is the **method-aware** retry predicate. Unlike `RetryPolicy.builder().predicate(...)` which only sees the `Throwable`, this interface receives both the `Method` and the `Throwable`, enabling context-aware decisions.

The evaluation chain for deciding whether to retry is:
1. Check `includes` — if the exception is NOT in the includes set, → no retry
2. Check `excludes` — if the exception IS in the excludes set, → no retry  
3. Check `predicate` (if configured) — invoke `shouldRetry(method, throwable)` to determine
4. If all checks pass → retry

### Philosophy

Predicates separate **retry policy logic** from **business logic**. The service method doesn't need to know HOW retry decisions are made — it just throws exceptions naturally. The predicate encapsulates the decision criteria, making it testable, reusable, and changeable without modifying business code.

---

## 4. Reactive @Retryable (Mono/Flux)

**File:** `src/main/java/com/resilience/service/ReactiveInventoryService.java`

### Syntax

```java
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
```

### Semantics

When `@Retryable` is applied to a method returning `Mono` or `Flux`, the interceptor does NOT re-invoke the method on each retry. Instead, it applies Reactor's built-in `retry()` operator to the returned reactive pipeline.

**Critical implementation detail:** Because the retry re-subscribes to the same `Mono`/`Flux` instance, you must use `Mono.defer()` or `Flux.defer()` to create a **lazy, per-subscription** source. Without `defer()`, the `Mono.error(...)` or `Flux.error(...)` would simply replay the same error on each retry subscription.

The `@Retryable` interceptor converts its annotation attributes into a Reactor `RetrySpec`:
- `maxRetries` → `Retry.max(maxRetries)` 
- `delay` → `Retry.backoff()` or `Retry.fixedDelay()`

### Philosophy

Reactive retry demonstrates that Spring's resilience model is **paradigm-agnostic**. The same `@Retryable` annotation works for both imperative and reactive code thanks to the interceptor pattern. The framework detects the return type and applies the appropriate retry strategy — transparently adapting to the programming model you choose.

---

## 5. @ConcurrencyLimit

**File:** `src/main/java/com/resilience/service/AuditService.java`

### Syntax

```java
@ConcurrencyLimit(5)  // type-level: all methods share 5 permits
public class AuditService {

    @ConcurrencyLimit(3)  // method-level: overrides class limit
    public void logEvent(String event) throws InterruptedException {
        // ... do work ...
    }

    public void logAudit(String entry) {
        // Uses class-level limit of 5
    }
}
```

### Semantics

`@ConcurrencyLimit` controls how many concurrent invocations of the annotated method (or all methods in a class) are allowed. When the limit is exceeded:

- **Default behavior:** The calling thread **blocks** until a permit becomes available (semaphore-style throttling).
- **`ThrottlePolicy.REJECT`:** The framework throws `InvocationRejectedException` immediately when the limit is exceeded (fail-fast).

The limit is tracked per `Method` for method-level annotations and per class for type-level annotations. Method-level annotations **override** type-level limits for that specific method.

### Philosophy

Concurrency limits protect **downstream resources** (databases, APIs, file systems) from being overwhelmed by too many concurrent calls. Unlike retry (which handles transient failures), concurrency limiting prevents failures by proactively controlling load.

---

## 6. Programmatic RetryTemplate

**File:** `src/main/java/com/resilience/retry/RetryTemplateExamples.java`

### Syntax

```java
RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(3));
try {
    return template.execute(new Retryable<String>() {
        @Override
        public String execute() {
            // ... retryable logic ...
            if (shouldFail) throw new RuntimeException("...");
            return "success";
        }
        @Override
        public String getName() {
            return "myOperation";
        }
    });
} catch (RetryException e) {
    // e.getRetryCount() — how many retries were attempted
    // e.getCause() — the last original exception
    // e.getExceptions() — all exceptions (List<Throwable>)
    return "FAILED: " + e.getCause().getMessage();
}
```

### Semantics

`RetryTemplate` is the **programmatic counterpart** to `@Retryable`. Use it when:
- You need fine-grained control within a method (not the whole method)
- The operation to retry is not a Spring bean (no proxy available)
- You want to conditionally apply retry based on runtime state

Key API:
- `execute(Retryable<R>)` — returns `R` or throws `RetryException` (wraps original exception, implements `RetryState`)
- `invoke(Supplier<R>)` — returns `R` or throws the **original** exception (does NOT wrap in RetryException)
- `invoke(Runnable)` — void version

The default `RetryTemplate` (no-arg constructor) uses `RetryPolicy.withDefaults()` which retries 3 times with 1-second delay.

### Philosophy

Programmatic retry acknowledges that **not every retry scenario fits the declarative model**. Sometimes you need to decide within a method whether retry is appropriate, or you need to compose retry with other patterns. `RetryTemplate` gives you the same robust retry engine used by `@Retryable`, but with imperative control.

---

## 7. RetryPolicy Builder API

**File:** `src/main/java/com/resilience/retry/RetryPolicyBuilderExamples.java`

### Syntax

```java
// Only retry on IOException
RetryPolicy policy = RetryPolicy.builder()
    .includes(IOException.class)
    .build();

// Include RTE, exclude IllegalArgumentException
RetryPolicy policy = RetryPolicy.builder()
    .includes(RuntimeException.class)
    .excludes(IllegalArgumentException.class)
    .build();

// Custom predicate
RetryPolicy policy = RetryPolicy.builder()
    .predicate(t -> t.getMessage() != null && t.getMessage().contains("retryable"))
    .build();

// Exponential backoff
RetryPolicy policy = RetryPolicy.builder()
    .backOff(new ExponentialBackOff(50, 2.0))
    .build();

// Fixed delay + max retries
RetryPolicy policy = RetryPolicy.builder()
    .delay(Duration.ofMillis(10))
    .maxRetries(2)
    .build();
```

### Builder Attributes

| Method | Type | Purpose |
|--------|------|---------|
| `includes(Class...)` | Exception types | Only retry on these |
| `excludes(Class...`) | Exception types | Never retry on these |
| `predicate(Predicate<Throwable>)` | Functional | Custom decision logic |
| `maxRetries(long)` | Count | Max retry attempts |
| `delay(Duration)` | Time | Base delay between retries |
| `jitter(Duration)` | Time | Randomize delay ± this amount |
| `multiplier(double)` | Factor | Exponential backoff multiplier |
| `maxDelay(Duration)` | Time | Cap for multiplied delay |
| `backOff(BackOff)` | Strategy | Complete BackOff control |

### Philosophy

The builder API follows the **fluent builder** pattern common throughout Spring. It provides a clean, readable, and type-safe way to construct complex policies. Each call returns the builder, enabling chaining. The `build()` method validates the configuration and produces an immutable `RetryPolicy`.

---

## 8. Custom RetryPolicy & BackOff

**File:** `src/main/java/com/resilience/retry/CustomRetryPolicyExamples.java`

### Syntax

```java
public static class RateLimitRetryPolicy implements RetryPolicy {
    private final int maxRetries;
    private final BackOff backOff;

    public RateLimitRetryPolicy(int maxRetries, Duration rateLimitWindow) {
        this.maxRetries = maxRetries;
        this.backOff = new FixedBackOff(rateLimitWindow.toMillis(), maxRetries);
    }

    @Override
    public boolean shouldRetry(Throwable throwable) {
        return true;  // Always retry (up to maxRetries via BackOff)
    }

    @Override
    public BackOff getBackOff() {
        return backOff;
    }
}

// Usage
RetryPolicy policy = new RateLimitRetryPolicy(5, Duration.ofMillis(50));
RetryTemplate template = new RetryTemplate(policy);
String result = template.execute(new CountingRetryable(succeedAfter, "myOp"));
```

### Retryable<R> vs Supplier<R>

The `execute(Retryable<R>)` method accepts `Retryable<R>` which is a functional interface:

```java
public interface Retryable<R> {
    R execute() throws Throwable;
    default String getName() { return getClass().getName(); }
}
```

Key differences from `Supplier<R>`:
- `execute()` throws `Throwable` (checked exceptions are allowed)
- `getName()` provides a descriptive name for logging/listening
- The `RetryException` wrapper preserves retry count information

### Semantics

Implementing `RetryPolicy` directly gives you **complete control** over retry decisions:
- `shouldRetry(Throwable)` — decide whether to retry based on the exception
- `getBackOff()` — provide a custom BackOff strategy
- `getTimeout()` — optionally provide a timeout duration

`BackOff` implementations control the delay between retries:
- `FixedBackOff` — constant delay, configured with `(interval, maxAttempts)`
- `ExponentialBackOff` — exponentially increasing delay, configured with `(initialInterval, multiplier)`, with setters for `maxInterval`, `jitter`, `maxAttempts`, `maxElapsedTime`

### Philosophy

Custom implementations treat retry as a **pluggable strategy** rather than a fixed behavior. This follows the Strategy pattern and Open/Closed Principle: you can introduce novel retry behaviors (like rate-limit-aware retry, circuit-breaker-aware retry, or cost-based retry) without modifying the retry infrastructure.

---

## 9. RetryListener

**File:** `src/main/java/com/resilience/retry/RetryListenerExamples.java`

### Syntax

```java
RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(3));

template.setRetryListener(new RetryListener() {
    @Override
    public void beforeRetry(RetryPolicy policy, Retryable<?> callback) {
        log.info("About to retry {}", callback.getName());
    }

    @Override
    public void onRetrySuccess(RetryPolicy policy, Retryable<?> callback, Object result) {
        log.info("Retry succeeded: {}", result);
    }

    @Override
    public void onRetryFailure(RetryPolicy policy, Retryable<?> callback, Throwable error) {
        log.warn("Retry failed: {}", error.getMessage());
    }

    @Override
    public void onRetryPolicyExhaustion(RetryPolicy policy, Retryable<?> callback, RetryException exception) {
        log.warn("Exhausted after {} retries", exception.getRetryCount());
    }
});

// Composite (multiple listeners)
template.setRetryListener(new CompositeRetryListener(List.of(listener1, listener2)));
```

### Listener Methods

| Method | Called When | Purpose |
|--------|-------------|---------|
| `onRetryableExecution` | Before first execution | Tracking/initialization |
| `beforeRetry` | Before each retry attempt | Logging, metrics |
| `onRetrySuccess` | After successful execution | Success counting |
| `onRetryFailure` | After each failed retry | Error counting |
| `onRetryPolicyExhaustion` | When max retries reached | Alerting, escalation |
| `onRetryPolicyInterruption` | When thread interrupted | Cleanup |
| `onRetryPolicyTimeout` | When retry times out | Timeout tracking |

All methods are `default` in the interface — implement only what you need.

### Philosophy

Listeners implement the **Observer pattern** for retry lifecycle events. They enable **cross-cutting concerns** (logging, metrics, alerting, audit) to be cleanly separated from both the retry policy and the business logic. The `CompositeRetryListener` enables composing multiple independent listeners without coupling.

---

## 10. MethodRetryEvent

**File:** `src/main/java/com/resilience/event/MethodRetryEventListener.java`

### Syntax

```java
@Component
public class MethodRetryEventListener {
    @EventListener
    public void onMethodRetry(MethodRetryEvent event) {
        log.warn("RETRY EVENT: method={}, exception={}: {}",
                event.getMethod().getName(),
                event.getFailure().getClass().getSimpleName(),
                event.getFailure().getMessage());
    }
}
```

### Semantics

`MethodRetryEvent` is a Spring `ApplicationEvent` (extends `MethodFailureEvent`) published by the `@Retryable` interceptor when a retry occurs. It carries:
- `getMethod()` — the `java.lang.reflect.Method` being retried
- `getFailure()` — the `Throwable` that triggered the retry
- `isRetryAborted()` — whether retry was aborted (e.g., by predicate)

Because it's a standard Spring event, any `@EventListener` method can observe it. Events are published synchronously in the same thread.

### Philosophy

Events enable **loosely coupled observation** of resilience behavior. Your business code doesn't need to know about monitoring — the event system decouples the event producer (@Retryable interceptor) from the consumer (your listener). This follows Spring's event-driven programming model and meshes naturally with Spring Boot's actuator and metrics infrastructure.

---

## 11. Includes + Excludes + Predicate Interaction

**File:** `src/main/java/com/resilience/service/InvoiceService.java`

### Syntax

```java
@Retryable(
    includes = RuntimeException.class,
    excludes = ArithmeticException.class,
    maxRetries = 2,
    delay = 50,
    predicate = TransientFailurePredicate.class
)
public String generateInvoice(String orderId) {
    int attempt = attemptCounter.incrementAndGet();
    log.info("generateInvoice({}) attempt #{}", orderId, attempt);
    if (attempt == 1) {
        // RuntimeException + "transient" → matches includes + predicate → RETRIED
        throw new RuntimeException("transient: DB unavailable");
    }
    // ArithmeticException → matches includes (RTE parent) BUT excluded → NO RETRY
    throw new ArithmeticException("division by zero (excluded)");
}
```

### Decision Flow

When an exception is thrown, the retry decision follows this chain:

```
                  ┌─────────────┐
                  │  Exception  │
                  │   Thrown    │
                  └──────┬──────┘
                         ▼
                  ┌─────────────┐
                  │   includes  │──── No ───→ NO RETRY
                  │    match?   │              (exception propagates)
                  └──────┬──────┘
                         │ Yes
                         ▼
                  ┌─────────────┐
                  │   excludes  │──── Yes ───→ NO RETRY
                  │    match?   │              (exception propagates)
                  └──────┬──────┘
                         │ No
                         ▼
                  ┌─────────────┐
                  │   predicate │──── No ───→ NO RETRY
                  │  shouldRetry│              (exception propagates)
                  └──────┬──────┘
                         │ Yes
                         ▼
                   ┌───────────┐
                   │   RETRY   │
                   └───────────┘
```

In this example:
- **Attempt 1:** `RuntimeException("transient: DB unavailable")` — `includes` matches (RTE), `excludes` does not match (not ArithmeticException), `predicate.shouldRetry()` returns true (message contains "transient") → **RETRY**
- **Attempt 2:** `ArithmeticException("division by zero (excluded)")` — `includes` matches (ArithmeticException is a RuntimeException), `excludes` matches (it IS ArithmeticException) → **NO RETRY**, exception propagates

### Philosophy

This layered evaluation demonstrates **defense in depth** for retry decisions:
- `includes` is the broadest filter (what types are eligible)
- `excludes` provides exception-level exceptions (even within included types)
- `predicate` provides the finest granularity (message-level, context-level)

Together, they enable precise, maintainable retry policies without complex if/else chains in business logic.

---

## 12. Package Reference

### Core Retry (`spring-core`)

| Class | Package | Purpose |
|-------|---------|---------|
| `RetryTemplate` | `o.s.core.retry` | Programmatic retry engine |
| `RetryPolicy` | `o.s.core.retry` | Retry policy interface + builder |
| `RetryPolicy.Builder` | `o.s.core.retry` | Fluent policy builder |
| `Retryable<R>` | `o.s.core.retry` | Functional interface for retry callbacks |
| `RetryListener` | `o.s.core.retry` | Retry lifecycle hooks |
| `RetryState` | `o.s.core.retry` | Retry state (count, exceptions) |
| `RetryException` | `o.s.core.retry` | Exception wrapping retry exhaustion |
| `RetryOperations` | `o.s.core.retry` | Common interface (execute + invoke) |
| `CompositeRetryListener` | `o.s.core.retry.support` | Composes multiple listeners |
| `DefaultRetryPolicy` | `o.s.core.retry` | Default implementation (package-private) |

### BackOff (`spring-core`)

| Class | Package | Purpose |
|-------|---------|---------|
| `BackOff` | `o.s.util.backoff` | Strategy interface for delay |
| `BackOffExecution` | `o.s.util.backoff` | Per-execution handle |
| `FixedBackOff` | `o.s.util.backoff` | Constant delay |
| `ExponentialBackOff` | `o.s.util.backoff` | Exponential delay |

### Resilience Annotations (`spring-context`)

| Annotation | Package | Purpose |
|------------|---------|---------|
| `@EnableResilientMethods` | `o.s.resilience.annotation` | Enables all resilience features |
| `@Retryable` | `o.s.resilience.annotation` | Declarative retry |
| `@ConcurrencyLimit` | `o.s.resilience.annotation` | Concurrency throttling |

### Resilience Retry (`spring-context`)

| Class | Package | Purpose |
|-------|---------|---------|
| `MethodRetryPredicate` | `o.s.resilience.retry` | Method-aware retry predicate |
| `MethodRetryEvent` | `o.s.resilience.retry` | Event published on retry |
| `MethodRetrySpec` | `o.s.resilience.retry` | Retry specification record |
| `AbstractRetryInterceptor` | `o.s.resilience.retry` | Base interceptor for AOP |
| `SimpleRetryInterceptor` | `o.s.resilience.retry` | Imperative retry interceptor |

### Event Base Class (`spring-context`)

| Class | Package | Purpose |
|-------|---------|---------|
| `MethodFailureEvent` | `o.s.context.event` | Base class for method failure events |

---

*Note: `o.s` is shorthand for `org.springframework`.*
