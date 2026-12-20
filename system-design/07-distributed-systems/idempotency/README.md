# Idempotency

> Status: DONE. Notes only, no runnable code.

## 1. Concept

An operation is **idempotent** when doing it several times has the same effect as doing it once. `status = 'PAID'` is idempotent; `balance = balance - 10` is not.

It matters because a timeout is ambiguous. The client cannot tell these apart:

```
1. Client ──✗                Server      request lost          → nothing happened
2. Client ───────► Server ✗              server crashed        → maybe half done
3. Client ───────► Server ──✗            response lost         → it DID happen
```

Not retrying risks losing the operation (case 1). Retrying risks doing it twice (case 3). Idempotency makes **retrying always safe**, which turns at-least-once delivery into an effectively-once result.

| Related idea | Difference |
|---|---|
| **Safe** (HTTP) | No state change at all (`GET`). Every safe method is idempotent, not the reverse |
| **Deduplication** | One way to *achieve* idempotency: recognize and drop repeats |
| **Commutative** | Order does not matter. Idempotent means *repetition* does not matter |
| **Exactly-once delivery** | Impossible in general; idempotency gives the same outcome |

Idempotency is about the **effect on state**, not the response. A second `DELETE` may return `404` and still be idempotent.

### HTTP methods

| Method | Safe | Idempotent |
|---|---|---|
| `GET`, `HEAD`, `OPTIONS` | Yes | Yes |
| `PUT`, `DELETE` | No | Yes |
| `POST` | No | **No**: needs an idempotency key |
| `PATCH` | No | Depends: `{"status":"PAID"}` yes, "add 1" no |

This is a contract the server must honour, not something HTTP enforces.

## 2. Why It Matters for an Architect

- **Retries are everywhere, often out of your control:** clients, SDKs, gateways, service meshes, brokers, and users double-clicking.
- **It enables other patterns.** [Sagas](../saga-pattern), the [outbox](../../06-messaging-and-streaming/transactional-outbox), failover and message redelivery all assume idempotent receivers.
- **Duplicates cost real money and trust:** double charges, double shipments, repeated emails.
- **It must hold end to end.** An idempotent API that calls a non-idempotent payment provider is not idempotent.
- **It is cheap on day one and painful later,** because it changes API contracts and schemas.

## 3. Techniques

| Technique | How | Best for |
|---|---|---|
| **Set, don't change** | `SET status = 'SHIPPED'`, upsert, `PUT` of the full resource | Anything expressible as a final state |
| **Natural unique key** | `UNIQUE (order_id, type)` on payments | When the business already has an identity for the action |
| **Conditional write** | `UPDATE … WHERE status = 'PENDING'` or `WHERE version = ?` | State machines, out-of-order events |
| **Idempotency key** | Client sends a unique key; server stores the key and result | `POST` APIs that create or charge |
| **Dedup table (inbox)** | Insert the message id in the same transaction as the effect | Message consumers; see [Delivery Semantics](../../06-messaging-and-streaming/delivery-semantics) |
| **Client-generated id** | `PUT /orders/{uuid}` | You control both client and server |

**Use the first one that works, from the top.** An idempotency key store is the most general and the most work.

## 4. Scenario: An Idempotency-Key API

```http
POST /payments HTTP/1.1
Idempotency-Key: 5f0c2a1e-8b1d-4d0e-9a53-0c8e0f3b7a11
Content-Type: application/json

{"orderId": "42", "amount": "19.99", "currency": "EUR"}
```

| Situation | Server response |
|---|---|
| New key | Execute, store the result, return it |
| Known key, completed, same body | Return the **stored** response without executing |
| Known key, still running | `409 Conflict`: retry later |
| Known key, **different** body | `422 Unprocessable Content`: a client bug |
| Key missing on an endpoint that requires it | `400 Bad Request` |

These codes follow the IETF *Idempotency-Key* draft. Key rules:

1. **The client creates the key once per user intention** and reuses it on every retry. A new key per attempt protects nothing.
2. **Scope the key** by tenant or account and by operation, so one client can neither collide with another nor read its stored response.
3. **Store a hash of the request** to detect key reuse with different content.
4. **Decide what to store.** Keep successes and final business failures ("card declined"). Do not keep transient failures or validation errors, so the client can retry with the same key.
5. **Set a retention period** longer than any client's retry window (24 hours is common), and document it.

## 5. Scenario: Two Identical Requests at Once

"Check, then act" does not work:

```
Request 1: SELECT key → none          Request 2: SELECT key → none
Request 1: charge card                Request 2: charge card        → charged twice
```

The claim must be **atomic**, using a unique constraint:

```sql
CREATE TABLE idempotency_key (
    tenant_id    VARCHAR(64)  NOT NULL,
    idem_key     VARCHAR(255) NOT NULL,
    request_hash CHAR(64)     NOT NULL,
    response     JSONB,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, idem_key)
);
```

```java
// The key, the business change and the stored response commit together or not at all.
@Transactional   // READ COMMITTED (PostgreSQL's default)
public PaymentResponse create(String tenant, String key, PaymentRequest request) {
    String hash = fingerprint(request);                       // SHA-256 of the canonical request

    int claimed = jdbc.update("""
            INSERT INTO idempotency_key (tenant_id, idem_key, request_hash)
            VALUES (?, ?, ?) ON CONFLICT DO NOTHING""", tenant, key, hash);

    if (claimed == 0) {                                       // someone already completed this key
        StoredResult stored = jdbc.queryForObject("""
                SELECT request_hash, response FROM idempotency_key
                 WHERE tenant_id = ? AND idem_key = ?""", storedResultMapper, tenant, key);
        if (!stored.requestHash().equals(hash)) {
            throw new IdempotencyKeyReusedException(key);     // mapped to 422
        }
        return stored.response();
    }

    PaymentResponse response = payments.record(tenant, request);
    jdbc.update("""
            UPDATE idempotency_key SET response = ?::jsonb
             WHERE tenant_id = ? AND idem_key = ?""", toJson(response), tenant, key);
    return response;
}
```

How PostgreSQL handles the race: the second `INSERT` **waits** for the first transaction. If that commits, the second gets 0 rows and returns the stored response. If it rolls back, the second claims the key and proceeds. No "in progress" state is needed.

This works only because the effect is in the **same database**.

## 6. Scenario: The Effect Is an External Call

You cannot put a payment provider's API inside your transaction, and holding one open during a slow call exhausts the connection pool. Split it:

| Step | Action | If we crash right after |
|---|---|---|
| 1 | Tx 1: insert the key as `IN_PROGRESS` with a `locked_until` time | Lock expires, the next attempt continues |
| 2 | Call the provider **with an idempotency key derived from ours** | The next attempt calls again; the provider deduplicates |
| 3 | Tx 2: store the result, mark `COMPLETED` | Retries get the stored result |

Requests that arrive while `IN_PROGRESS` is locked get `409`. A background job resumes expired rows so the operation finishes even if the client never retries.

**If the provider has no idempotency support:** query it by your reference before retrying, reconcile daily against its reports, and choose which error you prefer, duplicate or missing.

## 7. Scenario: Out-of-Order Duplicates

A consumer handles `OrderShipped (v3)`, then receives a late duplicate of `OrderPaid (v2)`. "Set the status" is idempotent for each message, yet would move the order backwards. A version check handles repeats and reordering together:

```sql
UPDATE order_view SET status = :status, version = :v
 WHERE order_id = :id AND version < :v;      -- 0 rows: duplicate or outdated, ignore
```

Versions come from the producer (an aggregate version), not a wall clock ([Clocks and Ordering](../clocks-and-ordering)).

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Key storage | Same database: atomic with the effect, adds a write | Redis `SET NX EX`: fast; not atomic with the effect and may be lost on failover |
| Key source | Client-generated: covers the whole path | Server-derived from the content: no client change, but may merge two intended identical requests |
| Concurrent duplicate | Wait for the first: simple for the client, holds a connection | Return `409`: frees resources, client must retry |
| Retention | Long: catches late retries, more storage | Short: cheap, late duplicates slip through |
| Stored data | Full response: exact replay, may hold personal data | Resource id only: small, response rebuilt and may differ |

## 9. Anti-patterns

- **A new key on each retry.**
- **`SELECT` then `INSERT`** without a unique constraint.
- **Saving the key and the effect in separate transactions** when one is possible.
- **Deduplicating by content alone:** two coffees at the same price within a minute may both be real.
- **Keys not scoped to a tenant:** another customer could receive a stored response.
- **Retrying a non-idempotent call** through a generic `@Retry` or a gateway policy.
- **Caching a transient `500`** so the client can never succeed with that key.
- **Never deleting old keys.**

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Key store | PostgreSQL / MySQL unique constraint; Redis `SET key value NX EX 86400` where an occasional duplicate is tolerable |
| Where to put it | Service method as above; a `HandlerInterceptor` or filter cannot share the business transaction easily |
| Conditional writes | JPA `@Version`, `UPDATE … WHERE` with an affected-row check |
| Message consumers | Inbox table; Spring Integration `IdempotentReceiverInterceptor` + `MetadataStore` |
| Safe retries | Resilience4j `Retry`, Spring Retry: only around idempotent calls, with back-off and jitter |
| Kafka producer | `enable.idempotence=true` (covers producer retries only) |
| Cleanup | Scheduled delete in batches, or drop time-based partitions |

The HTTP contract is described from the API designer's side in [REST API Design](../../02-networking-and-apis/rest-api-design).

## 11. Design Checklist

- [ ] Every state-changing operation classified: naturally idempotent, keyed, or not retryable
- [ ] Keys created per intention, reused on retry, and scoped by tenant
- [ ] Key claimed atomically through a unique constraint
- [ ] Key and effect in one transaction, or a recovery path defined
- [ ] Same key with a different body is rejected
- [ ] Keys passed on to downstream providers
- [ ] Retention longer than the maximum retry or redelivery window; cleanup in place
- [ ] Tests: sequential duplicate, concurrent duplicate, crash between steps

---

## 12. Interview Questions

1. **What is idempotency and why does it matter in distributed systems?**
   Repeating an operation has no further effect. A timeout does not reveal whether the operation happened, so clients must retry, and retries must be harmless.

2. **Which HTTP methods are idempotent?**
   `GET`, `HEAD`, `OPTIONS`, `PUT` and `DELETE` by definition. `POST` is not, and `PATCH` depends on its content.

3. **How would you make `POST /payments` idempotent?**
   Require a client-generated `Idempotency-Key`, claim it through a unique constraint in the same transaction as the payment, store the response, and replay it on repeats.

4. **Two requests with the same key arrive at the same moment. What happens?**
   The unique constraint lets one win. The other waits and returns the stored result, or gets `409`.

5. **The server crashes after charging the card but before saving the result. Now what?**
   The retry calls the provider again with the same derived key; the provider returns the original charge, which we then store.

6. **Where do you store the keys, database or Redis?**
   The database when the effect is in that database, since they commit together. Redis suits short windows where a rare duplicate is acceptable.

7. **How do you make "add 10 points" idempotent?**
   Insert a ledger row with a unique event id and derive the balance from the ledger, or apply the increment in the same transaction as the insert of that id.

8. **Is `DELETE` idempotent if the second call returns 404?**
   Yes. The resource is gone after either call; only the response differs.

---

## 13. References

- RFC 9110, *HTTP Semantics*, section 9.2.2 (Idempotent Methods)
- IETF draft, *The Idempotency-Key HTTP Header Field*
- Stripe API documentation, *Idempotent requests*
- Brandur Leach, *Implementing Stripe-like Idempotency Keys in Postgres*
- Amazon Builders' Library, *Making retries safe with idempotent APIs* (Malcolm Featonby)
- Pat Helland, *Idempotence Is Not a Medical Condition* (ACM Queue, 2012)
