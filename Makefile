.PHONY: run build clean test test-all
.PHONY: api-basic api-configured api-predicate api-reactive api-concurrency
.PHONY: api-template api-policy-builder api-policy-custom api-listener api-events api-excludes
.PHONY: test-basic test-configured test-predicate test-reactive test-concurrency
.PHONY: test-template test-policy-builder test-policy-custom test-listener test-events test-excludes

PORT ?= 8080
BASE_URL ?= http://localhost:$(PORT)

run:
	mvn spring-boot:run

build:
	mvn compile -q

clean:
	mvn clean -q

test test-all:
	mvn test

# ── API endpoints ──────────────────────────────────────────────

api-basic:
	curl -s "$(BASE_URL)/demo/retryable/basic" | jq .

api-configured:
	curl -s "$(BASE_URL)/demo/retryable/configured" | jq .

api-predicate:
	curl -s "$(BASE_URL)/demo/retryable/predicate" | jq .

api-reactive:
	curl -s "$(BASE_URL)/demo/retryable/reactive" | jq .

api-concurrency:
	curl -s "$(BASE_URL)/demo/concurrency-limit" | jq .

api-template:
	curl -s "$(BASE_URL)/demo/retry-template/basic" | jq .

api-policy-builder:
	curl -s "$(BASE_URL)/demo/retry-policy/builder" | jq .

api-policy-custom:
	curl -s "$(BASE_URL)/demo/retry-policy/custom" | jq .

api-listener:
	curl -s "$(BASE_URL)/demo/retry-listener" | jq .

api-events:
	curl -s "$(BASE_URL)/demo/retry-events" | jq .

api-excludes:
	curl -s "$(BASE_URL)/demo/retryable/excludes-demo" | jq .

api-all: api-basic api-configured api-predicate api-reactive api-concurrency \
         api-template api-policy-builder api-policy-custom api-listener api-events api-excludes

# ── curl smoke-tests (with timing) ──────────────────────────────

test-basic:
	@echo "=== Topic 1: @Retryable (basic) ==="
	time curl -s "$(BASE_URL)/demo/retryable/basic" | jq .

test-configured:
	@echo "=== Topic 2: @Retryable (configured) ==="
	time curl -s "$(BASE_URL)/demo/retryable/configured" | jq .

test-predicate:
	@echo "=== Topic 3: @Retryable (predicate) ==="
	time curl -s "$(BASE_URL)/demo/retryable/predicate" | jq .

test-reactive:
	@echo "=== Topic 4: @Retryable (reactive) ==="
	time curl -s "$(BASE_URL)/demo/retryable/reactive" | jq .

test-concurrency:
	@echo "=== Topic 5: @ConcurrencyLimit ==="
	time curl -s "$(BASE_URL)/demo/concurrency-limit" | jq .

test-template:
	@echo "=== Topic 6: RetryTemplate ==="
	time curl -s "$(BASE_URL)/demo/retry-template/basic" | jq .

test-policy-builder:
	@echo "=== Topic 7: RetryPolicy builder ==="
	time curl -s "$(BASE_URL)/demo/retry-policy/builder" | jq .

test-policy-custom:
	@echo "=== Topic 8: Custom RetryPolicy ==="
	time curl -s "$(BASE_URL)/demo/retry-policy/custom" | jq .

test-listener:
	@echo "=== Topic 9: RetryListener ==="
	time curl -s "$(BASE_URL)/demo/retry-listener" | jq .

test-events:
	@echo "=== Topic 10: MethodRetryEvent ==="
	time curl -s "$(BASE_URL)/demo/retry-events" | jq .

test-excludes:
	@echo "=== Topic 2b: includes/excludes interaction ==="
	time curl -s "$(BASE_URL)/demo/retryable/excludes-demo" | jq .
