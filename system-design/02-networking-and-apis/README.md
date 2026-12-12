# Module 02 – Networking and APIs

How services talk to each other and to clients: the protocols underneath (HTTP, TLS, DNS) and the API styles on top (REST, gRPC, GraphQL, real-time push), plus how to evolve them without breaking anyone. Each topic has detailed notes (`README.md`) and runnable Java 21 examples with JUnit 5 tests.

The examples use only the JDK: real HTTP/HTTPS servers on `com.sun.net.httpserver`, clients on `java.net.http.HttpClient`, and hand-written versions of the core protocol mechanics (protobuf encoding, GraphQL execution, WebSocket framing) so you can see how they work. Each README maps the code to the production library or Spring feature you would actually use.

| # | Topic | What you'll be able to do | Demo class |
|---|---|---|---|
| 1 | [HTTP / HTTPS / TLS](http-https-tls) | Count round trips, reuse connections, use caching headers and compression, debug certificate trust, hostname and mTLS failures | `com.sysdesign.http.HttpDemo` |
| 2 | [DNS](dns) | Explain resolution and caching, choose TTLs, use DNS routing policies, fix JVM DNS caching | `com.sysdesign.dns.DnsDemo` |
| 3 | [REST API Design](rest-api-design) | Design resources, status codes and RFC 9457 errors; add idempotency keys, ETag concurrency and cursor pagination | `com.sysdesign.rest.RestDemo` |
| 4 | [gRPC](grpc) | Read the protobuf wire format, evolve schemas safely, pick call types, propagate deadlines, load balance HTTP/2 | `com.sysdesign.grpc.GrpcDemo` |
| 5 | [GraphQL](graphql) | Explain over/under-fetching, fix N+1 with batching, validate and limit query cost, plan federation | `com.sysdesign.graphql.GraphQlDemo` |
| 6 | [WebSockets and SSE](websockets-and-sse) | Choose polling vs SSE vs WebSocket, resume streams, scale out with a backplane, handle slow consumers | `com.sysdesign.realtime.RealtimeDemo` |
| 7 | [API Versioning](api-versioning) | Pick a versioning scheme, detect breaking changes, deprecate and sunset, evolve with adapters and tolerant readers | `com.sysdesign.versioning.VersioningDemo` |

**Suggested order:** 1 → 2 → 3 → 7 → 4 → 5 → 6. Protocols first, then REST and how to version it, then the alternatives to REST and when each wins.

## Choosing an API style

| Need | Default choice |
|---|---|
| Public API, partners, browsers, cacheable reads | REST + JSON ([REST API Design](rest-api-design)) |
| Internal service-to-service, low latency, polyglot, streaming | gRPC ([gRPC](grpc)) |
| Many client screens with different data needs, aggregation over services | GraphQL / BFF ([GraphQL](graphql)) |
| Server pushes updates to clients | SSE, or WebSocket if clients also send often ([WebSockets and SSE](websockets-and-sse)) |
| Decoupled, asynchronous, survives consumer downtime | Messaging (Module 06) |

## Build and run

Requires JDK 21+ and Maven 3.9+. From this folder:

```bash
mvn test                                   # build all seven topics and run every test
mvn test -pl grpc                          # one topic only
java -cp rest-api-design/target/classes com.sysdesign.rest.RestDemo
```

Swap in any topic folder and demo class from the table above. The servers bind to random free ports on `127.0.0.1`, so nothing conflicts and nothing is exposed. The TLS scenario runs the JDK's `keytool` to create throwaway certificates in a temp folder.

## Layout

```
02-networking-and-apis/
├── pom.xml                         # parent: Java 21, JUnit 5
└── <topic>/
    ├── README.md                   # notes: concept, scenarios, trade-offs, interview Q&A
    ├── pom.xml
    └── src/
        ├── main/java/com/sysdesign/<topic>/   # one package per scenario + a *Demo runner
        └── test/java/com/sysdesign/<topic>/   # JUnit tests for every scenario
```
