# gRPC

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

**gRPC** is a high-performance RPC framework, open-sourced by Google in 2015 and now a CNCF project. You define services and messages in a `.proto` file (**Protocol Buffers**), generate typed client and server code for any language, and calls run over **HTTP/2**.

```protobuf
syntax = "proto3";
package shop.quotes.v1;

service QuoteService {
  rpc GetQuote (QuoteRequest) returns (Quote);                 // unary
  rpc WatchQuotes (QuoteRequest) returns (stream Quote);       // server streaming
  rpc UploadTrades (stream Trade) returns (TradeSummary);      // client streaming
  rpc Trade (stream Order) returns (stream Fill);              // bidirectional streaming
}

message QuoteRequest { string symbol = 1; }
message Quote { string symbol = 1; int64 price_cents = 2; }
```

### What happens on the wire

```
HTTP/2 POST /shop.quotes.v1.QuoteService/GetQuote
  content-type: application/grpc
  grpc-timeout: 300m                      <- the remaining deadline travels with the call
  [5-byte prefix: compressed flag + length][protobuf bytes]
HTTP/2 200
  [protobuf response bytes]
  trailers: grpc-status: 0  grpc-message: ...   <- errors live here, not in the HTTP status
```

### gRPC vs REST

| | REST + JSON | gRPC + Protobuf |
|---|---|---|
| Contract | OpenAPI (optional, often drifts) | `.proto` (mandatory, code is generated from it) |
| Payload | Text JSON, self-describing | Binary, 2–10× smaller, faster to parse |
| Transport | HTTP/1.1 or 2 | HTTP/2 only (HTTP/3 emerging) |
| Streaming | SSE / WebSockets on the side | Built in, all four directions |
| Browser support | Native | Needs gRPC-Web + proxy, or Connect |
| Human debugging | `curl`, browser | `grpcurl`, Postman, reflection |
| Caching by CDNs/proxies | Yes (GET) | No (everything is POST) |
| Deadlines, cancellation | DIY | Built in and propagated |
| Best for | Public APIs, browsers, partners | Internal service-to-service, mobile, streaming, polyglot |

## 2. Why It Matters for an Architect

- **Internal east-west traffic** in large estates (Google, Netflix, Uber, Square) is often gRPC: lower latency and CPU, typed contracts across Java, Go and Python teams.
- **The `.proto` file is the API contract** and it compiles. Schema evolution rules (field numbers) decide whether a deploy breaks old clients.
- **Deadlines and cancellation** propagate across the call graph. This is a key tool against cascading failures.
- **Infrastructure must understand HTTP/2.** Classic L4 load balancers pin all calls to a few backends. You need an L7 proxy (Envoy, a service mesh) or client-side load balancing.
- **Edge strategy:** gRPC inside, REST/JSON or GraphQL at the edge, often generated from the same proto (grpc-gateway, Envoy transcoding).

## 3. Scenario: The Wire Format

[`ProtoWriter`](src/main/java/com/sysdesign/grpc/wire/ProtoWriter.java) and [`ProtoReader`](src/main/java/com/sysdesign/grpc/wire/ProtoReader.java) implement the protobuf encoding by hand:

```
int64 a = 1, value 150    -> 08 96 01
int64 field 1, value -1   -> 11 bytes (negative int64 is 10-byte varint + tag)
sint64 field 1, value -1  -> 08 01 (zig-zag)
string name = 2, "Ada"    -> 12 03 41 64 61
User as protobuf: 53 bytes; as JSON: 104 bytes (2.0x)
```

How to read `08 96 01`:
- `08` = tag = (field number 1 << 3) | wire type 0 (varint).
- `96 01` = 150 as a varint: 7 bits per byte, low bits first, high bit = "more bytes follow".

What follows:
- **Field names are never sent**, only numbers. That is most of the size win, and why numbers are the real contract.
- **Default values are not sent** in proto3 (0, "", false). You cannot tell "unset" from "zero" unless you use `optional` or wrapper types.
- Use `sint32`/`sint64` for fields that are often negative. Plain `int64` spends 10 bytes on -1.
- Field numbers 1–15 take one tag byte, so give them to the most frequent fields.

## 4. Scenario: Schema Evolution

[`UserMessages`](src/main/java/com/sysdesign/grpc/wire/UserMessages.java) has a v1 and a v2 (v2 adds `phone = 6`):

```
v2 bytes read by a v1 client -> UserV1[id=7, name=Grace, ...]  (phone skipped)
v1 bytes read by a v2 client -> UserV2[id=8, name=Linus, ..., phone=]  (phone = default "")
field 2 changed from string to int64 -> v1 client fails: field 2 has wire type 0, expected 2
```

| Change | Safe? |
|---|---|
| Add a field with a new number | ✅ Old readers skip it; new readers see a default for old data |
| Remove a field | ✅ if you mark the number `reserved` so nobody reuses it |
| Rename a field | ✅ on the wire (names are not sent) ❌ for JSON transcoding |
| Change a field's type | ❌ (some int32/int64/uint/bool changes are wire-compatible, but don't) |
| Reuse a field number | ❌ Old clients misread the data, sometimes silently |
| Change a field number | ❌ It is a different field |
| Add an enum value | ⚠️ Old clients see an unknown value; always define `UNSPECIFIED = 0` |
| Change `repeated` ↔ singular | ❌ |

```protobuf
message User {
  reserved 4;              // removed field "roles": the number can never come back
  reserved "roles";
  ...
}
```

Enforce this in CI with **`buf breaking`**, which compares the proto against the main branch and fails on incompatible changes. Version **packages** (`shop.quotes.v1` → `v2`) only for real breaks.

## 5. Scenario: The Four Call Types

[`QuoteService`](src/main/java/com/sysdesign/grpc/streaming/QuoteService.java) uses the same `StreamObserver` shape as grpc-java:

```
unary          GetQuote(ACME)         -> [Quote[symbol=ACME, priceCents=12345]]
unary          GetQuote(NOPE)         -> NOT_FOUND: unknown symbol NOPE
server stream  WatchQuotes(GLOBEX)    -> [9870, 9869, 9872, 9867], completed=true
client stream  UploadTrades(3 trades) -> [TradeSummary[trades=3, notionalCents=720000]]
bidi           Trade: sent o-1        -> got [Fill[orderId=o-1, quantity=5, priceCents=12345]]
bidi           Trade: sent o-2        -> got Fill[orderId=o-2, quantity=8, priceCents=9870]
```

| Type | Use cases | Watch out for |
|---|---|---|
| Unary | Most calls | Like REST, plus deadlines |
| Server streaming | Price feeds, large result sets in chunks, progress | Long-lived streams pin to one backend; reconnect and resume logic |
| Client streaming | Uploads, telemetry batches | Server only replies at the end |
| Bidirectional | Chat, trading, collaborative sessions, mesh control planes | Flow control (`isReady()` / `onReady`), state per stream, harder to load balance |

Streams are long-lived HTTP/2 streams. Plan for reconnects (deploys and LB idle timeouts will cut them), keepalive pings, and max-connection-age so load rebalances.

## 6. Scenario: Deadline Propagation

[`DeadlinePropagation`](src/main/java/com/sysdesign/grpc/deadline/DeadlinePropagation.java) models gateway → orders (50 ms) → inventory (100 ms) → pricing (400 ms) with a 300 ms client deadline:

```
fixed 1 s timeout per hop:   -> DEADLINE_EXCEEDED after 300 ms; server work 550 ms, wasted 550 ms
deadline propagated:         -> DEADLINE_EXCEEDED after 300 ms; server work 300 ms, wasted 300 ms, cancelled in pricing
fast path (150 ms of work):  -> OK after 150 ms
```

- gRPC sends the **remaining** time in `grpc-timeout` on every hop. In grpc-java, the server's `Context` carries the deadline and outgoing calls inherit it automatically.
- When the caller gives up, everything downstream is cancelled. This saves capacity exactly when the system is overloaded, which stops retry storms and cascades.
- **Always set a deadline.** gRPC's default is *no deadline*, so a hung server holds resources forever. Use `stub.withDeadlineAfter(300, MILLISECONDS)` on every call.
- Server code should check `Context.current().isCancelled()` in long loops and stop.

## 7. Scenario: Status Codes and Retries

[`GrpcStatus`](src/main/java/com/sysdesign/grpc/status/GrpcStatus.java):

```
INVALID_ARGUMENT     code  3  -> HTTP 400  retry automatically: no
NOT_FOUND            code  5  -> HTTP 404  retry automatically: no
DEADLINE_EXCEEDED    code  4  -> HTTP 504  retry automatically: no
RESOURCE_EXHAUSTED   code  8  -> HTTP 429  retry automatically: yes
UNAVAILABLE          code 14  -> HTTP 503  retry automatically: yes
ABORTED              code 10  -> HTTP 409  retry automatically: no
UNAUTHENTICATED      code 16  -> HTTP 401  retry automatically: no
an ingress answers plain HTTP 404 -> client sees UNIMPLEMENTED (check routing, not the service)
an ingress answers plain HTTP 502 -> client sees UNAVAILABLE
```

- `UNAVAILABLE` is the canonical "retry with backoff" code. Configure retries declaratively in the gRPC **service config** (`retryPolicy` with `maxAttempts`, backoff and `retryableStatusCodes`), or hedging.
- `DEADLINE_EXCEEDED`: the work may have happened. Retry only idempotent calls.
- Rich errors: `google.rpc.Status` with details (`BadRequest`, `RetryInfo`, `ErrorInfo`) is the gRPC equivalent of problem details.
- When a client sees `UNIMPLEMENTED` for a method that exists, the request probably never reached the service (ingress path or host routing).

## 8. Scenario: Load Balancing HTTP/2

[`ConnectionPinning`](src/main/java/com/sysdesign/grpc/lb/ConnectionPinning.java) with 4 clients, 8 backends and 1000 calls each:

```
L4 (per connection): [1000, 0, 0, 0, 1000, 1000, 1000, 0]
L7 / client-side:    [500, 500, 500, 500, 500, 500, 500, 500]
```

An L4 balancer (AWS NLB, kube-proxy for a ClusterIP Service) picks a backend once per **connection**. gRPC multiplexes every call on one long-lived connection, so half the pods sit idle while the others overload. New pods from autoscaling get no traffic until clients reconnect.

Fixes:

| Option | How |
|---|---|
| L7 proxy | Envoy, Istio/Linkerd sidecar, AWS ALB (gRPC target groups), NGINX `grpc_pass`: balance per request |
| Client-side LB | grpc-java `round_robin` policy plus DNS of a **headless** Kubernetes Service (returns all pod IPs) or xDS |
| Server-side push | `maxConnectionAge` on the server (e.g. 5 min) forces clients to reconnect and rebalance |

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Internal API style | gRPC: speed, types, streaming, deadlines | REST: simplicity, curl-ability, caching, fewer moving parts |
| Public / browser API | gRPC-Web or Connect: one contract | REST/GraphQL gateway in front (transcoding) |
| Load balancing | Proxy/mesh: transparent to apps, extra hop and ops | Client-side: no extra hop, but a smart client in every language |
| Contract changes | Evolve in place (add fields) | New package version (`v2`) and run both |
| Payload | Protobuf binary: small, fast | JSON over gRPC (possible), easier to debug, loses the size win |

## 10. Anti-patterns

- **No deadlines** (the default!) or a fixed timeout per hop that ignores the caller's budget.
- **Reusing or renumbering fields,** or changing types, with no `buf breaking` check in CI.
- **gRPC behind an L4 LB** with no client-side balancing, so load is uneven and autoscaling doesn't help.
- **Treating gRPC as a free lunch for public APIs:** browsers, partners and CDNs speak HTTP/JSON.
- **Giant messages** (default max 4 MB). Stream large data in chunks instead.
- **One channel per call.** Like HTTP clients, a `ManagedChannel` is expensive; create one per target and share it.
- **Retrying everything,** including non-idempotent calls on `DEADLINE_EXCEEDED`.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Core | grpc-java (`grpc-netty-shaded`, `grpc-protobuf`, `grpc-stub`), `protobuf-maven-plugin` / Gradle protobuf plugin |
| Spring | **Spring gRPC** (official, Spring Boot 3.4+/4) or `grpc-spring-boot-starter` (net.devh) |
| Deadlines | `stub.withDeadlineAfter(...)`, `Context.current().getDeadline()` |
| Retries / hedging | Service config `retryPolicy` / `hedgingPolicy`, `enableRetry()` on the channel |
| Load balancing | `defaultLoadBalancingPolicy("round_robin")`, `dns:///orders-headless:9090`, xDS |
| Interceptors | `ClientInterceptor` / `ServerInterceptor` for auth, metrics, tracing (OpenTelemetry instrumentation) |
| Testing | `grpc-inprocess` (`InProcessServerBuilder`), `GrpcCleanupRule` |
| Contract tooling | `buf lint`, `buf breaking`, Buf Schema Registry |
| Debugging | `grpcurl`, server reflection (`ProtoReflectionService`), Postman |
| Browser / JSON | gRPC-Web + Envoy, Connect protocol, grpc-gateway, Envoy JSON transcoding |

## 12. Design Checklist

- [ ] Proto style guide: package versioning (`.v1`), `UNSPECIFIED = 0` enums, `reserved` for removed fields
- [ ] `buf breaking` in CI
- [ ] Deadline on every client call, propagated across hops
- [ ] Retry policy limited to `UNAVAILABLE` (and idempotent methods), with backoff and limits
- [ ] L7 or client-side load balancing; `maxConnectionAge` set
- [ ] One shared channel per target; keepalive configured for long streams
- [ ] mTLS between services, plus auth metadata (JWT) in interceptors
- [ ] Message size limits and streaming for large payloads
- [ ] Edge story for browsers and partners (gateway or transcoding)

## 13. Code Examples

| Package | Scenario |
|---|---|
| [`wire`](src/main/java/com/sysdesign/grpc/wire) | Hand-written protobuf encoder/decoder (varints, zig-zag, tags, length-delimited), JSON size comparison, v1/v2 compatibility |
| [`streaming`](src/main/java/com/sysdesign/grpc/streaming) | Unary, server, client and bidirectional streaming with the `StreamObserver` model |
| [`deadline`](src/main/java/com/sysdesign/grpc/deadline) | Propagated deadline vs fixed per-hop timeouts |
| [`status`](src/main/java/com/sysdesign/grpc/status) | Status codes, HTTP mapping both ways, retryability |
| [`lb`](src/main/java/com/sysdesign/grpc/lb) | Connection-level (L4) vs request-level (L7) balancing of HTTP/2 traffic |

The examples implement the protocol ideas in plain Java so they run without code generation. In a real project you write the `.proto`, generate stubs with `protoc`, and use grpc-java or Spring gRPC.

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl grpc
java -cp grpc/target/classes com.sysdesign.grpc.GrpcDemo
```

---

## 14. Interview Questions

1. **Why is gRPC faster than REST/JSON?**
   Binary protobuf (no field names, varints, cheap parsing), HTTP/2 multiplexing and header compression on long-lived connections, and generated code with no reflection-based mapping.

2. **When would you not use gRPC?**
   Public or browser-facing APIs, when you need HTTP caching or CDNs, simple CRUD where JSON tooling matters more, or teams and partners without protobuf tooling.

3. **How do you evolve a protobuf schema safely?**
   Only add fields with new numbers. Never reuse or renumber; mark removed ones `reserved`. Don't change types. Use `UNSPECIFIED = 0` for enums. Enforce with `buf breaking` and bump the package version for true breaks.

4. **What are the four gRPC call types? Give a use case each.**
   Unary (get order), server streaming (price feed), client streaming (upload telemetry), bidirectional (chat or trading session).

5. **How do deadlines work in gRPC and why do they matter?**
   The client sets an absolute deadline, and the remaining time travels in `grpc-timeout` to every hop. When it expires, the whole call tree is cancelled, which stops wasted work and cascading overload.

6. **Why does gRPC load balancing break behind an L4 load balancer, and how do you fix it?**
   HTTP/2 puts all calls on one long-lived connection, and L4 balances connections, not requests. Use an L7 proxy or mesh, client-side round robin over a headless service, and max connection age.

7. **How do you expose a gRPC service to browsers?**
   gRPC-Web through Envoy, the Connect protocol, or JSON transcoding (grpc-gateway, Envoy, Google API annotations) to offer REST from the same proto.

8. **Which gRPC errors should a client retry?**
   `UNAVAILABLE` (always transient), `RESOURCE_EXHAUSTED` with backoff, and `DEADLINE_EXCEEDED` only for idempotent methods. Never `INVALID_ARGUMENT`, `NOT_FOUND` or `PERMISSION_DENIED`.

9. **How do you handle authentication in gRPC?**
   TLS/mTLS on the channel for transport identity, plus per-call credentials (JWT or OAuth token) in metadata, validated by a server interceptor.

10. **gRPC vs a message broker for service communication?**
    gRPC is synchronous request/response with temporal coupling (both sides must be up). A broker is asynchronous and decoupled, buffers load and survives consumer downtime, but you get eventual consistency and harder tracing.

---

## 15. References

- grpc.io documentation: *Core concepts*, *Deadlines*, *Status codes*, *Retry*, *Load balancing*
- Protocol Buffers docs: *Encoding*, *Language guide (proto3)*, *Best practices / Dos and Don'ts*
- Buf docs: *Breaking change detection*
- Kubernetes blog, *gRPC Load Balancing on Kubernetes without Tears*
- Google *API Design Guide* (AIP), *Errors* (AIP-193)
- Spring gRPC reference: https://docs.spring.io/spring-grpc/reference/
