# Workshop: Core Resilience Features in Spring Framework 7

**Duration:** ~90 minutes  
**Level:** Intermediate Java / Spring developers  
**Format:** Hands-on, build-as-we-go from a blank project

---

## Setup (10 min)

### Prerequisites

- Java 17+ and `$JAVA_HOME` set
- Maven 3.9+ (`mvn --version`)
- Your IDE of choice (VS Code, IntelliJ, Eclipse)
- curl (`curl --version`)

### Verify the skeleton

```bash
git clone <repo-url> spring7-resilience
cd spring7-resilience
git checkout tags/workshop-start  # or the initial scaffold commit
```

If you're starting from scratch, create the project structure:

```
spring7-resilience/
├── pom.xml
├── src/main/java/com/resilience/
│   ├── Spring7ResilienceApplication.java
│   ├── config/
│   │   └── ResilienceConfig.java
│   ├── model/
│   │   └── OrderResult.java
│   └── service/
│       └── predicate/
│           └── TransientFailurePredicate.java
├── src/main/resources/
│   └── application.properties
└── src/test/java/com/resilience/
```

### pom.xml essentials

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.0.0</version>
</parent>

<properties>
    <java.version>17</java.version>
    <spring-framework.version>7.0.7</spring-framework.version>
</properties>

<dependencies>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-webflux</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-aspectj</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>
```

> `spring-boot-starter-aspectj` replaces the old `spring-boot-starter-aop` (renamed in Boot 4).
> The `spring-framework.version` override of `7.0.7` is needed because Boot 4.0.0 pins Spring 7.0.1 by default, which lacks `MethodRetryEvent` and `RetryState`.

### Application entry point

```java
package com.resilience;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class Spring7ResilienceApplication {
    public static void main(String[] args) {
        SpringApplication.run(Spring7ResilienceApplication.class, args);
    }
}
```

### Configuration

```java
package com.resilience.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

@Configuration
@EnableResilientMethods
public class ResilienceConfig {
}
```

> `@EnableResilientMethods` activates both `@Retryable` and `@ConcurrencyLimit` via a single annotation. Without it, the annotations are silently ignored.

### Checkpoint

```bash
mvn compile -q    # Should succeed with no errors
```

---

## Exercise 1: @Retryable (Basic) — 10 min

**Goal:** Annotate a method with bare `@Retryable` and observe retry behavior.

### Step 1: Create NotificationService

```java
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

    public int getAttemptCounter() { return attemptCounter; }
    public void reset() { attemptCounter = 0; }
}
```

### Step 2: Register the bean in ResilienceConfig

```java
@Bean
public NotificationService notificationService() {
    return new NotificationService();
}
```

> `@Retryable` only works on Spring-managed beans. Calling `sendBasic()` from another bean (not from within the same class) triggers the AOP proxy.

### Step 3: Write a quick test

```java
@SpringBootTest
class Spring7ResilienceApplicationTests {
    @Autowired NotificationService notificationService;

    @Test
    void basicRetryAttemptsMultipleTimes() {
        notificationService.reset();
        assertThatThrownBy(() -> notificationService.sendBasic())
                .isInstanceOf(RuntimeException.class);
        System.out.println("Total attempts: " + notificationService.getAttemptCounter());
    }
}
```

### Discussion Point

> **Instructor:** The bare `@Retryable` uses defaults: 3 retries (4 attempts), 1-second delay, retry on any exception. Check the console — you'll see 4 log lines with 1-second gaps. The excessive delay is why bare defaults are rarely production-ready.

### Common Pitfall

**Self-invocation:** Adding `@Retryable` to a method and calling it from another method in the same class bypasses the proxy. The retry won't fire. Always call `@Retryable` methods from a different bean.

---

## Exercise 2: @Retryable (Configured) — 10 min

**Goal:** Fine-tune retry with exponential backoff, jitter, and exception filtering.

### Step 1: Create ShippingService

```java
package com.resilience.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;
import java.util.concurrent.atomic.AtomicInteger;

public class ShippingService {

    private static final Logger log = LoggerFactory.getLogger(ShippingService.class);
    private final AtomicInteger attemptCounter = new AtomicInteger(0);

    @Retryable(
            includes = IllegalStateException.class,
            maxRetries = 4,
            delay = 100,
            multiplier = 2,
            maxDelay = 1000,
            jitter = 10
    )
    public String ship(String orderId) {
        int attempt = attemptCounter.incrementAndGet();
        log.info("ship({}) attempt #{}", orderId, attempt);
        if (attempt <= 3) {
            throw new IllegalStateException("Shipping service unavailable (attempt " + attempt + ")");
        }
        return "SHIPPED-" + orderId;
    }

    public int getAttemptCounter() { return attemptCounter.get(); }
    public void reset() { attemptCounter.set(0); }
}
```

### Step 2: Register the bean

```java
@Bean
public ShippingService shippingService() { return new ShippingService(); }
```

### Step 3: Discuss the delay calculation

Ask the group: "What delays will we see between retries?"

```
Retry 1: 100ms ± 10ms
Retry 2: 200ms ± 10ms   (100 × 2^1)
Retry 3: 400ms ± 10ms   (100 × 2^2)
Retry 4: 800ms ± 10ms   (100 × 2^3, capped at maxDelay=1000)
```

### Try It

```java
@Test
void configuredRetrySucceeds() {
    shippingService.reset();
    String result = shippingService.ship("ORD-001");
    assertThat(result).startsWith("SHIPPED-");
    assertThat(shippingService.getAttemptCounter()).isEqualTo(4);
}
```

### Discussion Point

> **Instructor:** `includes` prevents wasting retries on non-retryable exceptions. Imagine retrying on `IllegalArgumentException` — it will never succeed because the argument is permanently wrong. Always pair `includes` with the specific exception types your operation actually encounters.

---

## Exercise 3: MethodRetryPredicate — 10 min

**Goal:** Implement a custom predicate that inspects the exception message to decide whether to retry.

### Step 1: Create the predicate

```java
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
```

### Step 2: Create PaymentService

```java
@Retryable(
        maxRetries = 5,
        delay = 200,
        multiplier = 1.5,
        predicate = TransientFailurePredicate.class
)
public String charge(String accountId, double amount) {
    int attempt = attemptCounter.incrementAndGet();
    log.info("charge({}, {}) attempt #{}", accountId, amount, attempt);
    if (attempt <= 4) {
        throw new RuntimeException("transient: gateway timeout");
    }
    return "TX-" + accountId + "-" + System.currentTimeMillis();
}
```

### Key Insight

The `MethodRetryPredicate` receives both the `java.lang.reflect.Method` and the `Throwable`. This allows context-aware decisions:

```java
public boolean shouldRetry(Method method, Throwable throwable) {
    if (method.getName().equals("charge")) {
        // Stricter policy for payment operations
        return throwable.getMessage() != null
                && throwable.getMessage().contains("transient")
                && !throwable.getMessage().contains("fatal");
    }
    return true; // lenient for other methods
}
```

### Exercise for the Group

> **Modify `TransientFailurePredicate`** to NOT retry if the method name contains "delete". Why might this be useful? (Answer: destructive operations should rarely be retried automatically.)

---

## Exercise 4: Reactive @Retryable — 10 min

**Goal:** See how the same annotation works with Mono/Flux return types.

### Create ReactiveInventoryService

```java
@Retryable(maxRetries = 3, delay = 50)
public Mono<String> checkStockMono(String sku) {
    return Mono.defer(() -> {
        int attempt = monoCounter.incrementAndGet();
        if (attempt <= 2) {
            return Mono.error(new RuntimeException("Inventory DB timeout"));
        }
        return Mono.just("IN_STOCK:" + sku);
    });
}
```

### Critical: Why `Mono.defer()`?

```
Without defer:         Mono.error(...) → retry → same error replayed → always fails
With Mono.defer():     supplier re-evaluated → counter increments → eventually succeeds
```

> **Live demo:** Remove `Mono.defer()` and show how retry never progresses. This is the #1 mistake with reactive retry.

### Step 2: Test it

```java
@Test
void reactiveMonoRetrySucceeds() {
    reactiveInventoryService.reset();
    String result = reactiveInventoryService.checkStockMono("SKU-TEST").block();
    assertThat(result).contains("IN_STOCK:");
}
```

---

## Exercise 5: @ConcurrencyLimit — 10 min

**Goal:** Protect shared resources by limiting concurrent executions.

### Create AuditService

```java
@ConcurrencyLimit(5)
public class AuditService {

    private final AtomicInteger activeCount = new AtomicInteger(0);
    private final AtomicInteger totalCalls = new AtomicInteger(0);

    @ConcurrencyLimit(3)
    public void logEvent(String event) throws InterruptedException {
        activeCount.incrementAndGet();
        totalCalls.incrementAndGet();
        Thread.sleep(50);
        activeCount.decrementAndGet();
    }

    public void logAudit(String entry) {
        activeCount.incrementAndGet();
        totalCalls.incrementAndGet();
        Thread.sleep(50);
        activeCount.decrementAndGet();
    }
}
```

### Discussion Point

> **Instructor:** The class-level limit of 5 applies to `logAudit`. The method-level limit of 3 on `logEvent` overrides the class limit. If we fire 10 threads at `logEvent`, only 3 run concurrently — the other 7 block. This is backpressure at the application level.

### Visualizing the throttling

Add a log line showing active count:

```java
log.info("logEvent({}) active={}", event, activeCount.get());
```

---

## Exercise 6: Programmatic RetryTemplate — 10 min

**Goal:** Use the same retry engine imperatively, without annotations.

```java
RetryTemplate template = new RetryTemplate(RetryPolicy.withMaxRetries(3));

String result = template.execute(new Retryable<String>() {
    @Override
    public String execute() {
        // retryable logic
        return "done";
    }
    @Override
    public String getName() {
        return "myOperation";
    }
});
```

### Why programmatic?

| Scenario | Annotation | Programmatic |
|----------|-----------|--------------|
| Method-level retry | ✅ Perfect | ❌ Overkill |
| Retry within a method | ❌ Can't | ✅ Natural |
| Conditional retry at runtime | ❌ Static | ✅ Dynamic |
| Non-Spring bean | ❌ No proxy | ✅ Works |
| Compose with other patterns | ❌ Awkward | ✅ Flexible |

### Try both paths

In `CustomRetryPolicyExamples.retryUsingExecute()`:

```java
try {
    return template.execute(new CountingRetryable(succeedAfter, "myOp"));
} catch (RetryException e) {
    // e.getRetryCount() — how many retries happened
    // e.getCause() — the last original exception
    return "FAILED: retryCount=" + e.getRetryCount();
}
```

> `execute()` wraps the last failure in a `RetryException`. The `invoke(Supplier)` method, by contrast, throws the original exception directly — useful when you want the original type to propagate.

---

## Exercise 7: RetryListener — 10 min

**Goal:** Observe the retry lifecycle for monitoring and alerting.

### Register a listener

```java
template.setRetryListener(new RetryListener() {
    @Override
    public void beforeRetry(RetryPolicy policy, Retryable<?> callback) {
        log.info("About to retry {}", callback.getName());
    }

    @Override
    public void onRetrySuccess(RetryPolicy policy, Retryable<?> callback, Object result) {
        log.info("Succeeded on retry: {}", result);
    }

    @Override
    public void onRetryPolicyExhaustion(RetryPolicy policy, Retryable<?> callback, RetryException ex) {
        log.warn("EXHAUSTED after {} retries", ex.getRetryCount());
        // 🔔 Send alert to PagerDuty / Slack
    }
});
```

### Multiple listeners

```java
template.setRetryListener(new CompositeRetryListener(
    List.of(loggingListener, metricsListener, alertingListener)
));
```

### Workshop Challenge

> **Add a third listener** that counts retries by exception type and logs a warning when a specific exception exceeds a threshold.

---

## Exercise 8: MethodRetryEvent — 5 min

**Goal:** Observe retry events via Spring's built-in event system.

```java
@Component
public class MethodRetryEventListener {
    private final List<MethodRetryEvent> events = new ArrayList<>();

    @EventListener
    public void onMethodRetry(MethodRetryEvent event) {
        events.add(event);
        log.warn("RETRY EVENT: method={}, exception={}",
                event.getMethod().getName(),
                event.getFailure().getClass().getSimpleName());
    }
}
```

### How it works

1. `@Retryable` interceptor catches an exception
2. Before retrying, it publishes a `MethodRetryEvent` via `ApplicationEventPublisher`
3. Any `@EventListener` method receives it — same thread, synchronously
4. The event carries the `Method`, the `Throwable`, and whether retry was aborted

---

## Exercise 9: Includes + Excludes + Predicate Interaction — 10 min

**Goal:** Understand the complete retry decision chain.

### Decision flow diagram

```
Exception thrown
    │
    ▼
┌──────────────┐
│  includes    │──No──→ Throw (no retry)
│  matches?    │
└──────┬───────┘
       │ Yes
       ▼
┌──────────────┐
│  excludes    │──Yes──→ Throw (no retry)
│  matches?    │
└──────┬───────┘
       │ No
       ▼
┌──────────────┐
│  predicate   │──No──→ Throw (no retry)
│  shouldRetry?│
└──────┬───────┘
       │ Yes
       ▼
    ┌──────┐
    │RETRY │
    └──────┘
```

### InvoiceService demo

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
        // → includes RTE ✓, excludes not an ArithmeticException ✓, predicate "transient" ✓ → RETRY
        throw new RuntimeException("transient: DB unavailable");
    }
    // → includes RTE ✓ (ArithmeticException IS a RuntimeException), excludes ArithmeticException ✗ → STOP
    throw new ArithmeticException("division by zero (excluded)");
}
```

### Workshop Challenge

> **What happens** if the first attempt throws `IllegalArgumentException` (not in includes) instead of `RuntimeException`? Trace through the decision tree.

---

## Putting It All Together — 5 min

### Build and run

```bash
mvn test              # 15 integration tests
mvn spring-boot:run   # start on port 8080
```

### Test endpoints

```bash
curl -s http://localhost:8080/demo/retryable/basic | jq .
curl -s http://localhost:8080/demo/retryable/configured | jq .
# ... see api-tests.http for all 11 endpoints
```

### Console observations

Watch the logs during retries:
```
sendBasic attempt #1
RETRY EVENT: method=sendBasic, exception=RuntimeException: SMTP server timeout
sendBasic attempt #2
RETRY EVENT: method=sendBasic, exception=RuntimeException: SMTP server timeout
...
sendBasic attempt #4
RETRY EVENT: method=sendBasic, exception=RetryException: ... exhausted
```

---

## Troubleshooting Guide

| Symptom | Likely Cause | Fix |
|---------|-------------|-----|
| `@Retryable` never retries | Missing `@EnableResilientMethods` | Add to a `@Configuration` class |
| `@Retryable` never retries | Calling method from same class (self-invocation) | Move call to a different bean |
| `@Retryable` never retries | Exception not in `includes` set | Check your `includes` / `value` attribute |
| Reactive retry always fails | Missing `Mono.defer()` / `Flux.defer()` | Wrap logic in `defer()` |
| `NoClassDefFoundError` for resilience classes | Spring Framework < 7.0 | Add `spring-framework.version` property |
| Retry not happening on IOException | Checked exception not declared in `throws` clause | IOException must be in `includes` AND the method must declare `throws IOException` |
| `RetryException` caught but no `getLastException()` | Spring Framework < 7.0.7 | Override to `7.0.7` in POM properties |
| `Thread.ofVirtual()` compile error | Java < 21 | Use `new Thread()` instead |

---

## Summary

| # | Feature | Declarative | Programmatic | Reactive support | Event support |
|---|---------|:-----------:|:------------:|:----------------:|:-------------:|
| 1 | @Retryable basic | ✅ | — | — | ✅ |
| 2 | @Retryable configured | ✅ | — | — | ✅ |
| 3 | MethodRetryPredicate | ✅ | — | — | ✅ |
| 4 | Reactive @Retryable | ✅ | — | ✅ | ✅ |
| 5 | @ConcurrencyLimit | ✅ | — | — | — |
| 6 | RetryTemplate | — | ✅ | — | — |
| 7 | RetryPolicy builder | — | ✅ | — | — |
| 8 | Custom RetryPolicy | — | ✅ | — | — |
| 9 | RetryListener | — | ✅ | — | ✅ |
| 10 | MethodRetryEvent | — | — | — | ✅ |

### Key Takeaways

1. **`@EnableResilientMethods`** is the single switch that enables all resilience annotations.
2. **`@Retryable`** handles 80% of use cases with just a few lines of code.
3. **Reactive retry** requires `Mono.defer()` — without it, retry re-subscribes to the same failed publisher.
4. **Programmatic `RetryTemplate`** fills the gaps where annotations can't reach (inner methods, non-Spring beans, conditional logic).
5. **`RetryPolicy.builder()`** is the cleanest way to construct policies — no XML, no boilerplate.
6. **Listeners and events** enable monitoring without coupling business code to infrastructure.
7. **The decision chain** (includes → excludes → predicate) provides defense-in-depth for retry decisions.
