# Webhooks: receiver + dispatcher (Spring Boot 3.5, Java 21)

A reference service that **receives** signed webhooks safely and **delivers** its own webhooks reliably.
Inbound events are relayed to a downstream subscriber, so one request exercises both halves:

```
sender ──POST /webhooks/events──▶ [verify HMAC + timestamp] ─▶ inbound_event (PK = event id) ─▶ 202
                                                                   │  InboxProcessor (poll, SKIP LOCKED)
                                                                   ▼
                                     one tx: mark PROCESSED + insert outbound_event (outbox)
                                                                   │  OutboxDispatcher (poll, lease)
                                                                   ▼
                                  signed POST ──▶ subscriber (WireMock)   2xx → DELIVERED
                                                                          408/429/5xx/timeout → backoff + retry → DEAD_LETTER
                                                                          other 4xx, 3xx → FAILED (no retry)
```

## Layout

| Path | What |
|---|---|
| `HmacSigner` | HMAC-SHA256 over `eventId.timestamp.body`, shared by both sides |
| `receiver/SignatureVerifier` | header checks, replay window, constant-time compare (`MessageDigest.isEqual`) |
| `receiver/WebhookReceiverController` | raw-bytes endpoint: verify → validate → `INSERT … ON CONFLICT DO NOTHING` → 202/200 |
| `receiver/InboxProcessor` | async processing; one transaction per event; poison events parked as `FAILED` |
| `dispatcher/OutboxService` | `enqueue()` – must run inside the caller's transaction (`MANDATORY`) |
| `dispatcher/OutboxDispatcher` | claim (lease) → send outside tx → record attempt + outcome |
| `dispatcher/RetryPolicy` | retryable classification, exponential backoff with equal jitter, `Retry-After` |
| `dispatcher/WebhookClient` | `RestClient` on JDK `HttpClient`: connect/read timeouts, no redirects, signing headers |
| `db/migration/V1__webhooks.sql` | `inbound_event`, `outbound_event`, `delivery_attempt` (Flyway) |
| `wiremock/mappings` | scripted subscriber: responds by envelope `type` |
| `scripts/demo.sh` | curl + openssl scenarios |

## Wire contract (both directions)

| Header | Value |
|---|---|
| `X-Event-Id` | unique id; the dedupe key |
| `X-Timestamp` | unix epoch seconds |
| `X-Signature-256` | `sha256=` + hex(HMAC-SHA256(secret, `{X-Event-Id}.{X-Timestamp}.{raw body}`)) |

The event id is inside the MAC; otherwise an attacker could replay a captured body under a fresh id within the
tolerance window and slip past deduplication. The body must be JSON with a string `type`.

Responses: `202` accepted · `200` duplicate (the sender should stop retrying) · `400` bad JSON or id ·
`401` bad or missing signature, or timestamp outside `webhook.inbound.tolerance` · `413` over 256 KB.

## Run it

Prerequisites: Docker Desktop running, JDK 21+, Maven 3.9+, and bash with curl and openssl (Git Bash works on Windows).

```bash
# 1. Infrastructure: Postgres on localhost:5433, WireMock subscriber on localhost:8089
docker compose up -d --wait

# 2a. App on the local JVM
mvn spring-boot:run
# 2b. …or the app in Docker as well
docker compose --profile app up -d --build --wait

# 3. Scenarios (run in another shell)
scripts/demo.sh all        # valid, duplicate, invalid, stale, retry
scripts/demo.sh status     # inbox, outbox and attempt tables
```

Expected after about 40 s (`scripts/demo.sh status`):

| type | outbound status | attempts | why |
|---|---|---|---|
| `order.created` | DELIVERED | 1 | 200 |
| `order.flaky` | DELIVERED | 3 | 503, 503, 200 (WireMock scenario; `retry` resets it) |
| `order.reject` | FAILED | 1 | 400 is permanent |
| `order.throttle` | DEAD_LETTER | 6 | 429 with `Retry-After: 5` and gaps of at least 5 s |
| `order.fail` | DEAD_LETTER | 6 | 503, with gaps growing about ×2 |

**Bruno:** open the `bruno/` folder as a collection and select the `local` environment. A collection-level
script signs each request. From a terminal, `cd bruno && bru run --env local` runs it with assertions.

Other things to inspect:

- Requests the subscriber received, with their signature headers: `curl localhost:8089/__admin/requests`
- Metrics: `curl localhost:8080/actuator/metrics/webhook.outbound.deliveries` (tag `outcome`); `http.server.requests` and `http.client.requests` come from Boot
- Re-drive a dead letter after fixing the subscriber:
  ```sql
  update outbound_event set status='PENDING', attempts=0, next_attempt_at=now() where id='…';
  ```
- Receive real webhooks from the internet: `ngrok http 8080` and point the sender at `https://<id>.ngrok.app/webhooks/events`

Signing by hand:

```bash
id=evt_1; ts=$(date +%s); body='{"type":"order.created"}'
sig="sha256=$(printf '%s.%s.%s' "$id" "$ts" "$body" | openssl dgst -sha256 -hmac "$WEBHOOK_INBOUND_SECRET" -hex | sed 's/^.*= *//')"
curl -i localhost:8080/webhooks/events -H 'Content-Type: application/json' \
  -H "X-Event-Id: $id" -H "X-Timestamp: $ts" -H "X-Signature-256: $sig" --data-binary "$body"
```

Tests: `mvn test` (Testcontainers starts its own Postgres). They cover the signature and replay rules,
retry classification and backoff bounds, and an end-to-end run: dedupe, then 503 → 503 → 200 delivery with the
signature checked, permanent rejection, and dead-lettering.

## Configuration

All settings are in `application.yml` under `webhook.*`; every one can be overridden with an environment variable
(`WEBHOOK_INBOUND_SECRET`, `WEBHOOK_OUTBOUND_SECRET`, `WEBHOOK_OUTBOUND_TARGET_URL`, `WEBHOOK_OUTBOUND_MAX_ATTEMPTS`, …).
The defaults in the file are **dev-only secrets**. Startup fails if a secret is shorter than 32 characters.

## Design trade-offs

**Fast ack, then async processing.** The request thread only verifies, dedupes and inserts, which takes milliseconds.
Senders time out at 5–30 s, and a timeout makes them retry, which is wasted work. The cost is that the sender
can't learn about business-level failures; those end up in `inbound_event.status = FAILED` with `last_error`.

**A DB-polled inbox, not `@Async`.** An in-memory executor would lose events that were already acknowledged if the
process crashed. A `RECEIVED` row survives restarts, and `FOR UPDATE SKIP LOCKED` lets N instances share the work
without coordination. The cost is up to `poll-interval-ms` of extra latency and some idle queries.

**Idempotency in the DB, not Redis.** The primary key on `inbound_event` is atomic with the stored event. A Redis
`SETNX` lock is a second system that can disagree with the DB: Redis says "seen" but the DB insert failed, or the
key expired while a retry is still possible. Redis is worth adding only as a front cache when duplicate traffic is
heavy enough to load the DB. That is why the compose file has no Redis service.

**Outbox plus leases.** A short transaction claims due rows and pushes `next_attempt_at` forward by `lease`. HTTP
runs with no transaction and no row lock held. A second short transaction records the outcome, and `@Version`
rejects the write if the lease expired and another instance re-claimed the row. If the process crashes mid-send,
the row becomes due again once the lease ends. Delivery is therefore **at-least-once**, and subscribers must dedupe
on `X-Event-Id`, as this receiver does. Keep `lease` above `connect-timeout + read-timeout`.

**Backoff tuning.** The delay is `min(max-delay, base × 2^(n-1))`, half fixed and half random ("equal jitter").
Jitter prevents a thundering herd when a subscriber recovers. Equal jitter, unlike full jitter, guarantees a
minimum gap before the next retry. The demo uses `base=1s, max-attempts=6` so it finishes in under a minute; in
production something like `base=30s, max-delay=6h, max-attempts=15` spreads retries over about a day, which is the
window most providers use. A longer `Retry-After` from the subscriber always wins.

**What is retried.** Timeouts, connection errors, 408, 429 and 5xx. Other 4xx responses are permanent (`FAILED`),
because sending the same bytes again gets the same answer. Redirects are not followed: following them would let a
subscriber bounce traffic to internal hosts (SSRF).

## Deliberately not included

- One fixed target URL: no subscription registry, per-subscriber secrets or secret rotation.
- Cleanup of old `inbound_event` and `delivery_attempt` rows: in production, delete rows older than the senders' retry horizon.
- A re-drive API: use the SQL above.
- A per-subscriber circuit breaker: the backoff already throttles a failing subscriber, and a breaker becomes worthwhile when there are many subscribers.
