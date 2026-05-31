# Feature Testing Guide

## Prerequisites

- Java 17+
- Maven
- [jq](https://jqlang.github.io/jq/) (recommended for `make` targets)
- VS Code with [REST Client](https://marketplace.visualstudio.com/items?itemName=humao.rest-client) extension (for `.http` file) or IntelliJ IDEA Ultimate (built-in `.http` support)

---

## Makefile

All `make` targets assume the app is already running on `http://localhost:8080`.

### Application lifecycle

| Target | Command | Description |
|--------|---------|-------------|
| `make run` | `mvn spring-boot:run` | Start the application |
| `make build` | `mvn compile -q` | Compile without tests |
| `make clean` | `mvn clean -q` | Clean build artifacts |
| `make test` | `mvn test` | Run all integration tests |

### API smoke tests (curl + jq)

Each target hits one endpoint and pipes through `jq` for pretty-printing:

| Target | Endpoint | Topic |
|--------|----------|-------|
| `make api-basic` | `/demo/retryable/basic` | 1. @Retryable (basic) |
| `make api-configured` | `/demo/retryable/configured` | 2. @Retryable (configured) |
| `make api-predicate` | `/demo/retryable/predicate` | 3. @Retryable with predicate |
| `make api-reactive` | `/demo/retryable/reactive` | 4. Reactive @Retryable |
| `make api-concurrency` | `/demo/concurrency-limit` | 5. @ConcurrencyLimit |
| `make api-template` | `/demo/retry-template/basic` | 6. RetryTemplate |
| `make api-policy-builder` | `/demo/retry-policy/builder` | 7. RetryPolicy builder |
| `make api-policy-custom` | `/demo/retry-policy/custom` | 8. Custom RetryPolicy |
| `make api-listener` | `/demo/retry-listener` | 9. RetryListener |
| `make api-events` | `/demo/retry-events` | 10. MethodRetryEvent |
| `make api-excludes` | `/demo/retryable/excludes-demo` | 2b. includes/excludes |
| `make api-all` | all of the above | All endpoints sequentially |

### Timed smoke tests

Same as above but prefixed with `test-` (e.g. `make test-basic`) and wrapped with `time` and a section header.

```bash
make run          # terminal 1: start the app
make test-all     # terminal 2: run all mvn tests
make test-basic   # terminal 2: hit the basic retry endpoint
```

---

## REST Client (.http)

File: `api-tests.http`

Compatible with:
- [VS Code REST Client](https://marketplace.visualstudio.com/items?itemName=humao.rest-client) — click **Send Request** above each block
- [IntelliJ IDEA Ultimate](https://www.jetbrains.com/help/idea/http-client-in-product-code-editor.html) — click the green ▶ icon

### Usage

1. Start the application: `make run`
2. Open `api-tests.http` in your editor
3. Send individual requests or use the scratch file runner

### Requests

| # | Block header | Endpoint | Description |
|---|-------------|----------|-------------|
| 1 | `### Topic 1` | `GET /demo/retryable/basic` | Default @Retryable — fails after 4 attempts |
| 2 | `### Topic 2` | `GET /demo/retryable/configured` | Configured @Retryable — succeeds on attempt 4 |
| 3 | `### Topic 3` | `GET /demo/retryable/predicate` | @Retryable with TransientFailurePredicate |
| 4 | `### Topic 4` | `GET /demo/retryable/reactive` | @Retryable on Mono and Flux |
| 5 | `### Topic 5` | `GET /demo/concurrency-limit` | @ConcurrencyLimit with 10 threads |
| 6 | `### Topic 6` | `GET /demo/retry-template/basic` | Programmatic RetryTemplate |
| 7 | `### Topic 7` | `GET /demo/retry-policy/builder` | RetryPolicy builder demos |
| 8 | `### Topic 8` | `GET /demo/retry-policy/custom` | Custom RateLimitRetryPolicy |
| 9 | `### Topic 9` | `GET /demo/retry-listener` | Single + CompositeRetryListener |
| 10 | `### Topic 10` | `GET /demo/retry-events` | Captured MethodRetryEvents |
| 11 | `### Topic 2b` | `GET /demo/retryable/excludes-demo` | includes/excludes/predicate interaction |

---

## Raw curl commands

```bash
# Topic 1
curl -s http://localhost:8080/demo/retryable/basic

# Topic 2
curl -s http://localhost:8080/demo/retryable/configured

# Topic 3
curl -s http://localhost:8080/demo/retryable/predicate

# Topic 4
curl -s http://localhost:8080/demo/retryable/reactive

# Topic 5
curl -s http://localhost:8080/demo/concurrency-limit

# Topic 6
curl -s http://localhost:8080/demo/retry-template/basic

# Topic 7
curl -s http://localhost:8080/demo/retry-policy/builder

# Topic 8
curl -s http://localhost:8080/demo/retry-policy/custom

# Topic 9
curl -s http://localhost:8080/demo/retry-listener

# Topic 10
curl -s http://localhost:8080/demo/retry-events

# Topic 2b
curl -s http://localhost:8080/demo/retryable/excludes-demo
```

Pipe through `jq` for pretty output:
```bash
curl -s http://localhost:8080/demo/retryable/basic | jq .
```

---

## Expected behavior summary

| Endpoint | Expected outcome | Retry behavior |
|----------|-----------------|----------------|
| `/demo/retryable/basic` | `"FAILED after attempts"` | 4 total attempts (exhausted), 3 retries with 1s delay |
| `/demo/retryable/configured` | `"SHIPPED-ORD-001"` | Succeeds on attempt 4, exponential backoff 100→200→400→800ms |
| `/demo/retryable/predicate` | `"TX-..."` | Succeeds on attempt 5, predicate filters for "transient" |
| `/demo/retryable/reactive` | `"IN_STOCK:SKU-42"` + warehouses list | Mono: 3 attempts, Flux: 2 attempts |
| `/demo/concurrency-limit` | totalCalls=10 | All 10 threads complete, throttled to 3 concurrent |
| `/demo/retry-template/basic` | `"SUCCESS-after-3-attempts"` | Default RetryTemplate, 3 attempts |
| `/demo/retry-policy/builder` | All 5 sub-tests shown | Various builder combinations |
| `/demo/retry-policy/custom` | Two results shown | Custom policy + execute() with RetryException |
| `/demo/retry-listener` | Two results shown | Listener logs all lifecycle events |
| `/demo/retry-events` | 4+ events captured | Events from the basic retry sequence |
| `/demo/retryable/excludes-demo` | `"EXCLUDED: ArithmeticException"` | ArithmeticException excluded from retry |
