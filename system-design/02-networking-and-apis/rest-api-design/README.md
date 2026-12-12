# REST API Design

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

**REST** (Representational State Transfer, Roy Fielding, 2000) is an architectural style for networked APIs: **resources** identified by URLs, manipulated through a **uniform interface** (HTTP methods), with **stateless** requests and **cacheable** responses. In practice "REST API" means resource-oriented JSON over HTTP that uses HTTP semantics properly.

### Design principles

| Principle | Good | Bad |
|---|---|---|
| Resources are nouns, plural | `GET /orders/42` | `GET /getOrder?id=42` |
| Methods carry the verb | `POST /orders`, `PATCH /orders/42` | `POST /orders/42/update` |
| Hierarchy for ownership only | `GET /customers/7/orders` | `/customers/7/orders/42/items/3/reviews` (deep nesting) |
| Actions that are not CRUD → a sub-resource or a command resource | `POST /orders/42/cancellation` | `POST /cancelOrder` |
| Status codes mean something | `201` + `Location` on create | `200 {"success":false}` |
| Consistent naming | `camelCase` or `snake_case` everywhere | A mix |
| Stateless | Every request carries its auth and context | Server-side "current page" session |

### Status codes you actually need

| Code | When |
|---|---|
| 200 OK | Successful read or update that returns a body |
| 201 Created | Resource created; include `Location` |
| 202 Accepted | Work queued (async); return a status URL |
| 204 No Content | Success, no body (DELETE) |
| 304 Not Modified | Conditional GET, cached copy is still valid |
| 400 Bad Request | Malformed syntax: bad JSON, bad query parameter |
| 401 Unauthorized | Not authenticated (no or invalid credentials) |
| 403 Forbidden | Authenticated but not allowed |
| 404 Not Found | No such resource (also used to hide existence from unauthorized users) |
| 405 Method Not Allowed | Wrong method; include `Allow` |
| 409 Conflict | Business-state conflict (order already shipped, duplicate unique value) |
| 412 Precondition Failed | `If-Match` did not match: someone else changed it |
| 415 Unsupported Media Type | Wrong `Content-Type` |
| 422 Unprocessable Content | Well-formed but fails validation |
| 428 Precondition Required | Server demands a conditional request (`If-Match`) |
| 429 Too Many Requests | Rate limited; include `Retry-After` |
| 500 / 502 / 503 / 504 | Server bug / bad upstream / overloaded or down / upstream timeout |

Rule of thumb: **4xx = the client must change something; 5xx = retrying the same request might work.** Clients and gateways build retry logic on this distinction.

### Richardson Maturity Model

| Level | What it means |
|---|---|
| 0 | One endpoint, everything is POST (RPC over HTTP) |
| 1 | Resources (multiple URLs) |
| 2 | HTTP methods and status codes used properly ← **most good APIs** |
| 3 | Hypermedia (HATEOAS): responses contain links to next actions |

A pragmatic middle ground: level 2 plus links where they clearly help, such as `next` in pagination and `Location` on create.

## 2. Why It Matters for an Architect

- **APIs outlive implementations.** Once external clients depend on a contract, changing it costs months. Get resource modeling, errors, pagination and versioning right the first time.
- **HTTP semantics are infrastructure contracts.** Gateways retry idempotent methods, CDNs cache GETs, and clients back off on 429/503. Wrong semantics break these.
- **Consistency across teams.** With 50 teams building APIs, an **API style guide** (errors, pagination, naming, versioning) plus linting (Spectral on OpenAPI) is what makes the platform usable.
- **Reliability:** idempotency keys and optimistic concurrency are what make retries and concurrent edits safe at scale.
- **Performance:** pagination strategy, field selection, compression and caching decide database load.

## 3. Scenario: Create and Read

The examples run a real server, [`OrdersApi`](src/main/java/com/sysdesign/rest/api/OrdersApi.java), on the JDK `HttpServer`:

```
POST /orders -> 201 {"id":1,"customer":"alice","item":"book","quantity":2,"status":"PLACED"}
   Location: /orders/1, ETag: "v1"
GET /orders/1 -> 200 {"id":1,"customer":"alice","item":"book","quantity":2,"status":"PLACED"}
GET with If-None-Match -> 304 (no body)
```

## 4. Scenario: Errors as Problem Details (RFC 9457)

Use one error format everywhere. RFC 9457 (which replaces RFC 7807) defines `application/problem+json`:

```
POST /orders -> 422 {"type":"https://api.shop.example/problems/validation","title":"Validation failed","status":422,
                     "detail":"3 field(s) are invalid","instance":"/orders",
                     "errors":[{"field":"customer","message":"is required"},{"field":"item","message":"is required"},
                               {"field":"quantity","message":"must be an integer between 1 and 100"}]}
POST /orders -> 400 {"type":".../malformed-json","title":"Bad Request","status":400,"detail":"Request body is not a valid JSON object: ..."}
GET /orders/999 -> 404 {"type":".../not-found","title":"Not Found","status":404,"detail":"Order 999 does not exist","instance":"/orders/999"}
DELETE /orders/1 -> 405 {"type":".../method-not-allowed",...}   Allow: GET, PATCH
```

- `type` is a stable URI that identifies the error kind; clients switch on it, never on `detail` text.
- Report **all** validation errors at once (with field paths), not one per round trip.
- Extensions such as `errors` and `traceId` are allowed.
- Never leak stack traces or SQL. The 500 handler in `OrdersApi` returns a generic message.
- Spring 6+: return `ProblemDetail` or throw `ErrorResponseException`. Set `spring.mvc.problemdetails.enabled=true` and add a `@RestControllerAdvice` for your own exceptions.

## 5. Scenario: Idempotency Keys

Networks fail after the server commits but before the client hears back. The client retries. Without protection, a POST creates a second order or a second charge.

```
first attempt -> 201 /orders/2
retry         -> 201 /orders/2, Idempotent-Replayed: true
same key, different body -> 422 Idempotency-Key checkout-7f3a was already used with a different request body
20 concurrent retries with one key -> orders created: [/orders/3]
```

How it works (the pattern used by Stripe and others, and an IETF draft):
1. The client generates a unique `Idempotency-Key` (UUID) per logical operation and reuses it on retries.
2. The server stores key → (request fingerprint, response) **atomically with the side effect** (same DB transaction, or a unique constraint on the key).
3. A repeat with the same key and same body replays the stored response. Same key with a different body is a client bug (422). A repeat while the first is still in flight gets 409 or waits.
4. Keys expire (e.g. after 24 h).

The demo uses `ConcurrentHashMap.computeIfAbsent` so concurrent retries create one order. In production the guarantee must come from the database, because there are many app instances.

## 6. Scenario: Optimistic Concurrency with ETag / If-Match

Two people edit the same order. Without a check, the second save silently overwrites the first (a **lost update**, see [Consistency Models](../../01-fundamentals/consistency-models)).

```
PATCH /orders/4 -> 428 {..."detail":"Send If-Match with the ETag you last read, so concurrent edits are not lost"}
editor A, If-Match "v1" -> 200, new ETag "v2"
editor B, If-Match "v1" -> 412 order 4 is at version 2, not 1; re-read the order and retry
change a cancelled order -> 409 Order 4 is CANCELLED and can no longer be changed
```

- The ETag is the row version (JPA `@Version`). `If-Match` makes the update a compare-and-set.
- **412** = your copy is stale (concurrency). **409** = the business state forbids this (rules). Clients handle them differently: re-read and merge vs show a message.
- 428 forces clients to opt in, so nobody can write blind.

## 7. Scenario: Pagination

```
page 1 GET /orders?limit=2                        -> ids [1, 2]
page 2 GET /orders?limit=2&cursor=YWZ0ZXI6Mg      -> ids [3, 4]
GET /orders?limit=500 -> 400 {..."detail":"limit must be between 1 and 100"}
```

Offset vs cursor on a newest-first feed while new posts arrive ([`FeedPagination`](src/main/java/com/sysdesign/rest/pagination/FeedPagination.java)):

```
page 1 (both): [20, 19, 18, 17, 16]  ... then 2 new posts are published
page 2 offset: [17, 16, 15, 14, 13]  <- 16 and 17 shown again
page 2 cursor: [15, 14, 13, 12, 11]
page 20,000 by offset scans 1,000,000 rows; by cursor scans 50
```

| | Offset (`?page=3&size=20`) | Cursor / keyset (`?cursor=...&limit=20`) |
|---|---|---|
| SQL | `ORDER BY id LIMIT 20 OFFSET 40` | `WHERE id > :last ORDER BY id LIMIT 20` |
| Deep pages | Slow: the DB reads and discards `OFFSET` rows | Constant: index seek |
| Concurrent inserts/deletes | Duplicates or skipped items | Stable |
| Jump to page N | Yes | No (next/previous only) |
| Total count | Easy (but `COUNT(*)` is itself expensive) | Usually omitted |
| Best for | Small admin tables, "page 3 of 7" UIs | Feeds, infinite scroll, APIs, exports |

Design rules:
- **Always cap `limit`** (default 20, maximum 100). An unbounded list endpoint is a DoS vector.
- Make the cursor **opaque** (base64 of the sort key) so you can change it later. Return a `next` link; clients follow links and never build cursors themselves.
- The cursor must contain **every sort column plus a unique tiebreaker**: `(created_at, id)`, not just `created_at`.
- Fetch `limit + 1` rows to know whether a next page exists without a count query.

## 8. More Design Topics

**Filtering, sorting, sparse fields:** `GET /orders?status=SHIPPED&sort=-createdAt&fields=id,status`. Whitelist sortable and filterable fields (indexes!).

**Long-running operations:** `POST /reports` → `202 Accepted` + `Location: /reports/jobs/91` → client polls (or gets a webhook) → `303 See Other` to the result.

**Bulk operations:** `POST /orders/batch` with per-item results (`207 Multi-Status`-like body), so one bad item doesn't fail all.

**Rate limiting headers:** `429` + `Retry-After`, and `RateLimit-Limit` / `RateLimit-Remaining` (IETF draft).

**HATEOAS-lite:** `Location`, `next`, `self`; Spring HATEOAS for full hypermedia.

**Contract first:** write the OpenAPI spec, review it (API review board), generate server stubs and clients (openapi-generator), and lint with Spectral in CI.

**Security basics:** authenticate every request (OAuth 2 bearer tokens), authorize per resource (prevent IDOR: `/orders/43` must check ownership), validate input, limit payload size, never put secrets in URLs (they end up in logs).

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Style | REST: cacheable, universal, tooling everywhere | gRPC (internal, fast, typed) / GraphQL (client-shaped queries) |
| Update | `PUT` full replace: simple, idempotent | `PATCH` (JSON Merge Patch / JSON Patch): smaller payloads; merge semantics to define |
| Pagination | Offset: random access | Cursor: stable and fast at depth |
| Validation errors | 400 for everything: simple | 400 syntax vs 422 semantics: more precise |
| IDs | Sequential: compact, sortable | UUID/ULID: no enumeration, can be generated by clients, no coordination |
| Envelope | Bare resource: simple | `{data, meta, links}`: room for paging and metadata |
| Concurrency | Last write wins: simple | ETag / If-Match: no lost updates; clients must handle 412 |

## 10. Anti-patterns

- **Verbs in URLs** and everything as POST (RPC wearing REST clothes).
- **200 with an error inside** the body. Monitoring, gateways and retries all see "success".
- **Unbounded collections** (`GET /orders` returns 2 million rows).
- **Leaking internals:** database IDs and columns 1:1 as the API, stack traces in errors.
- **Chatty APIs** that need 15 calls to render one screen. Add an aggregate endpoint or a BFF, or consider GraphQL.
- **Non-idempotent retries** of POST without keys.
- **Breaking changes without versioning** (renaming a field "because it's cleaner"). See [API Versioning](../api-versioning).
- **Inconsistent conventions** across services: three error formats, two pagination styles.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Controllers | Spring MVC `@RestController`, `ResponseEntity.created(uri).eTag(...)` |
| Errors | `ProblemDetail`, `ErrorResponseException`, `@RestControllerAdvice` |
| Validation | Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@Min`) → map to problem details |
| Optimistic locking | JPA `@Version` → ETag; `ObjectOptimisticLockingFailureException` → 412 |
| Pagination | Spring Data `Pageable` (offset), `ScrollPosition` / `Window` / keyset scrolling (Spring Data 3.1+) |
| Idempotency | Table with a unique key + response, written in the same `@Transactional` |
| Spec and docs | springdoc-openapi (code first) or openapi-generator (contract first) |
| Contract tests | Spring Cloud Contract, Pact |
| Clients | `RestClient`, `@HttpExchange` interfaces |
| Rate limiting | Bucket4j, Resilience4j `RateLimiter`, or the API gateway |

## 12. Design Checklist

- [ ] Resources and URLs reviewed: nouns, plural, shallow nesting
- [ ] Correct methods and status codes; `Location` on 201
- [ ] One error format (RFC 9457) with stable `type` URIs and field errors
- [ ] All list endpoints paginated with a maximum page size; cursor for large or changing data
- [ ] Idempotency keys on POSTs that create money or orders
- [ ] ETag + If-Match on resources edited concurrently
- [ ] Authentication on every endpoint; object-level authorization checks
- [ ] OpenAPI spec published, linted and versioned
- [ ] Rate limits and payload size limits
- [ ] Deprecation and versioning policy written down

## 13. Code Examples

| Package | Scenario |
|---|---|
| [`api`](src/main/java/com/sysdesign/rest/api) | Orders resource: routing, 201/Location, problem details, idempotency keys, ETag/If-Match, 405/404/428/412/409, cursor pagination |
| [`orders`](src/main/java/com/sysdesign/rest/orders) | In-memory store with versioned rows (compare-and-set) and keyset paging |
| [`pagination`](src/main/java/com/sysdesign/rest/pagination) | Offset vs cursor under concurrent inserts, and rows scanned at depth |
| [`json`](src/main/java/com/sysdesign/rest/json) | Minimal JSON reader/writer (stands in for Jackson) |
| [`client`](src/main/java/com/sysdesign/rest/client) | Shared `HttpClient` with timeouts |

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl rest-api-design
java -cp rest-api-design/target/classes com.sysdesign.rest.RestDemo
```

---

## 14. Interview Questions

1. **What makes an API RESTful?**
   Resources with URLs, a uniform interface (HTTP methods with their semantics), stateless requests, cacheable responses, and ideally hypermedia. Most "REST" APIs are Richardson level 2.

2. **PUT vs PATCH vs POST?**
   PUT replaces a resource at a known URL (idempotent). PATCH partially updates it (not idempotent by default). POST creates a subordinate resource or runs a command (not idempotent).

3. **How do you make POST safe to retry?**
   An idempotency key stored atomically with the side effect. Replay the stored response for repeats, and reject reuse with a different body.

4. **Offset vs cursor pagination?**
   Offset allows random access but is slow at depth and unstable under inserts. Cursor (keyset) is constant-time and stable, but next/previous only. Use cursor for feeds and large tables.

5. **How do you prevent lost updates in an API?**
   ETags from a version column. Clients send `If-Match`; the server does a compare-and-set and returns 412 on mismatch. Optionally require it (428).

6. **400 vs 422 vs 409 vs 412?**
   400: malformed request. 422: valid syntax but fails validation. 409: conflicts with the resource's current business state. 412: the precondition (ETag) failed because of a concurrent change.

7. **How do you design error responses?**
   RFC 9457 problem details: a stable `type` URI, title, status, detail, instance, and field-level errors, with no internals. The same format across every service.

8. **How do you model an action like "cancel order"?**
   As a state change (`PATCH {status: CANCELLED}`) or a command sub-resource (`POST /orders/42/cancellation`) that can carry a reason and be audited. Not `POST /cancelOrder`.

9. **How would you handle a request that takes 5 minutes?**
   `202 Accepted` with a job resource to poll, or a webhook or event on completion. Never hold the HTTP connection for minutes.

10. **How do you keep 50 teams' APIs consistent?**
    A style guide, OpenAPI-first design reviews, Spectral linting in CI, shared libraries for errors and pagination, and an API gateway or portal.

---

## 15. References

- Roy Fielding, *Architectural Styles and the Design of Network-based Software Architectures* (dissertation, ch. 5)
- RFC 9110 (HTTP Semantics), RFC 9457 (Problem Details), RFC 7396 (JSON Merge Patch), IETF draft *The Idempotency-Key HTTP Header Field*
- Microsoft *REST API Guidelines*, Google *API Design Guide* (AIP), Zalando *RESTful API Guidelines*
- Stripe API docs, *Idempotent requests*
- Arnaud Lauret, *The Design of Web APIs*
- Spring Framework reference, *Error Responses* (`ProblemDetail`)
