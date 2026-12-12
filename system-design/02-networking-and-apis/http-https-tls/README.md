# HTTP / HTTPS / TLS

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

**HTTP** is a request/response protocol: a client sends a method, a path, headers and an optional body; the server answers with a status code, headers and an optional body. Almost every service-to-service call in a Java estate (REST, gRPC, GraphQL, webhooks, health checks) runs on HTTP.

**HTTPS** is HTTP inside **TLS**, which provides three things:

| Guarantee | Mechanism | What it stops |
|---|---|---|
| **Confidentiality** | Symmetric encryption (AES-GCM, ChaCha20-Poly1305) with keys agreed by ECDHE | Eavesdropping on Wi-Fi, ISPs, cloud networks |
| **Integrity** | AEAD authentication tag on every record | Tampering, injected content |
| **Authentication** | Server certificate signed by a trusted CA, checked against the hostname | Impersonation, man-in-the-middle |

### HTTP versions

| Version | Transport | Key idea | Weakness |
|---|---|---|---|
| HTTP/1.1 (1997) | TCP | Text protocol, keep-alive connections | One request at a time per connection, so browsers open 6 connections per host. Head-of-line blocking. |
| HTTP/2 (2015) | TCP | Binary frames, **multiplexing** many streams on one connection, HPACK header compression | One lost TCP packet stalls every stream (TCP head-of-line blocking) |
| HTTP/3 (2022) | **QUIC over UDP** | Streams are independent in the transport; TLS 1.3 built in; connection migration (Wi-Fi to 4G) | UDP is sometimes blocked or throttled; more CPU per byte today |

### Anatomy of a request

```
GET /orders/42 HTTP/1.1            <- method, path, version
Host: api.shop.com                 <- required; enables virtual hosting
Accept: application/json           <- content negotiation
Accept-Encoding: gzip, br          <- compression negotiation
If-None-Match: "a1b2c3"            <- conditional request (caching)
Authorization: Bearer eyJ...       <- credentials

HTTP/1.1 304 Not Modified
ETag: "a1b2c3"
Cache-Control: max-age=60
```

### Method semantics (they drive retries, caching and proxies)

| Method | Safe | Idempotent | Cacheable | Typical use |
|---|---|---|---|---|
| GET | yes | yes | yes | Read |
| HEAD | yes | yes | yes | Metadata, existence checks |
| PUT | no | **yes** | no | Replace a resource |
| DELETE | no | **yes** | no | Remove |
| POST | no | **no** | rarely | Create, commands |
| PATCH | no | no (can be made so) | no | Partial update |

Proxies, load balancers and HTTP clients may retry idempotent methods automatically. A retried POST can charge a card twice unless you add an idempotency key (see [REST API Design](../rest-api-design)).

### The TLS 1.3 handshake

```
Client                                         Server
  | --- ClientHello (key share, SNI, ALPN) ---> |
  | <-- ServerHello (key share)                 |
  |     {Certificate, CertificateVerify,        |
  |      Finished}  (already encrypted) ------- |
  | --- {Finished} + first HTTP request ------> |      1 RTT after TCP
  | <-- HTTP response ------------------------- |
```

- **SNI** (Server Name Indication) tells the server which hostname you want, so one IP can host many certificates.
- **ALPN** negotiates `h2` or `http/1.1` during the handshake.
- **Forward secrecy:** session keys come from ephemeral ECDHE, so a leaked server private key cannot decrypt recorded traffic.
- TLS 1.2 needs 2 RTTs. TLS 1.3 needs 1. A resumed TLS 1.3 session can send data in the first flight (**0-RTT**). That data can be replayed by an attacker, so only use it for idempotent requests.

### Certificate validation (what "trusted" actually means)

1. The server sends its certificate chain: leaf, then intermediate(s).
2. The client builds a path to a **root CA in its trust store** (for the JDK: `$JAVA_HOME/lib/security/cacerts`).
3. Each signature, validity period and key usage is checked. Revocation is checked if configured (OCSP stapling, CRL).
4. **Hostname verification:** the hostname you dialed must match a **Subject Alternative Name** (SAN) in the leaf. The CN is ignored by modern clients.

**mTLS (mutual TLS):** the server also requests a client certificate and validates it. This is the basis of zero-trust service-to-service authentication and of service meshes (Istio and Linkerd issue a certificate to every pod).

## 2. Why It Matters for an Architect

- **Latency budgets are made of round trips.** A new TLS connection across continents costs 2–3 RTTs before any data moves. Connection reuse, edge TLS termination (CDN) and HTTP/2 or HTTP/3 often matter more than code speed.
- **Where TLS terminates is a security boundary.** At the CDN, the load balancer, the ingress, the sidecar, or the pod? Each hop after termination is plaintext unless you re-encrypt.
- **Certificates expire and cause outages.** Expired certs are among the most common causes of major outages. Automate issuance and rotation (ACME / Let's Encrypt, cert-manager, AWS ACM) and alert at 30 days.
- **HTTP semantics drive infrastructure behavior.** Idempotency, caching headers and status codes decide what CDNs cache, what gateways retry and what clients do on failure.
- **Compliance:** PCI DSS, HIPAA and most security reviews require TLS 1.2+ in transit, and often mTLS inside the network.

## 3. Scenario: Round Trips Before the First Byte

Model from [`HandshakeCost`](src/main/java/com/sysdesign/http/handshake/HandshakeCost.java) with RTT = 100 ms:

```
setup                    TTFB     10 calls, new conn   10 calls, kept alive
HTTP_TCP                200 ms                2000 ms                1100 ms
HTTPS_TLS12             400 ms                4000 ms                1300 ms
HTTPS_TLS13             300 ms                3000 ms                1200 ms
HTTPS_TLS13_0RTT        200 ms                2000 ms                1100 ms
HTTP3_QUIC              200 ms                2000 ms                1100 ms
HTTP3_QUIC_0RTT         100 ms                1000 ms                1000 ms
```

Takeaways:
- TLS 1.2 to TLS 1.3 saves one RTT per new connection, and HTTP/3 saves another.
- **Reusing connections beats every protocol upgrade.** 10 calls over TLS 1.3 take 3.0 s with new connections and 1.2 s kept alive.
- This is why CDNs terminate TLS near the user: the handshake runs over a 10 ms RTT, and the CDN reuses warm connections to the origin.

## 4. Scenario: Connection Reuse (real server)

[`ConnectionReuse`](src/main/java/com/sysdesign/http/reuse/ConnectionReuse.java) starts a local `HttpServer` that counts distinct client ports (one port = one TCP connection):

```
new client per call:   200 requests -> 200 TCP connections, 2440 ms
shared HttpClient:     200 requests ->   1 TCP connections,  484 ms
```

Five times slower even on localhost, where a handshake is nearly free. In production you also get:
- **Ephemeral port exhaustion:** each closed connection sits in `TIME_WAIT` for up to 2 minutes, and a busy client runs out of its ~28,000 ports.
- CPU spent on TLS handshakes (asymmetric crypto) on both sides.
- Load balancers that cap new connections per second.

**Java rule:** create one `HttpClient` / `RestClient` / `WebClient` (or one connection-pooled Apache/OkHttp client) per target and share it. Never build a client per request.

## 5. Scenario: HTTP Caching with ETags

[`ConditionalGetServer`](src/main/java/com/sysdesign/http/caching/ConditionalGetServer.java):

```
first GET               -> 200, 2042 bytes, ETag "e5f7110064113d09"
revalidate (unchanged)  -> 304, 0 bytes
revalidate (changed)    -> 200, 2046 bytes, new ETag "b5f1c30476265761"
```

| Header | Meaning |
|---|---|
| `Cache-Control: max-age=60` | Use the cached copy for 60 s without asking |
| `Cache-Control: no-cache` | You may store it, but revalidate before every use |
| `Cache-Control: no-store` | Never store it (secrets, personal data) |
| `Cache-Control: private` / `public` | Browser only / shared caches such as CDNs too |
| `ETag` + `If-None-Match` | Content fingerprint; the server answers 304 if unchanged |
| `Last-Modified` + `If-Modified-Since` | Same idea with timestamps (1-second resolution) |
| `stale-while-revalidate=30` | Serve stale for 30 s while refreshing in the background |
| `Vary: Accept-Encoding` | Cache key must include this request header |

Derive the ETag from the **content** (a hash) or a version column, not from the node or file timestamp. Otherwise every replica produces a different ETag and caches never hit. The same ETag also powers optimistic locking with `If-Match` (see [REST API Design](../rest-api-design)).

## 6. Scenario: Compression

[`Compression`](src/main/java/com/sysdesign/http/compression/Compression.java):

```
JSON list of 200 products:  16,532 ->  1,714 bytes (10% of original)
random bytes (like JPEG):   16,532 -> 16,560 bytes (100% of original)
```

- Compress text (JSON, HTML, JS, CSS) with gzip or Brotli. JSON APIs typically shrink 5–10×.
- Don't compress images, video, zip or encrypted data: it costs CPU and can grow the payload.
- Skip tiny responses (under ~1 KB); the header overhead wins. Spring Boot: `server.compression.enabled=true`, `min-response-size=1KB`.
- Security: compressing secrets together with attacker-controlled input over TLS leaks data (CRIME/BREACH). Don't compress responses that mix the two.

## 7. Scenario: TLS Trust, Hostname Verification and mTLS

[`TlsLab`](src/main/java/com/sysdesign/http/tls/TlsLab.java) creates self-signed certificates with `keytool`, starts real `HttpsServer`s and calls them with `HttpClient`:

```
client trusts the cert    -> 200 "hello anonymous" over TLSv1.3, TLS_AES_256_GCM_SHA384
JDK default trust store   -> rejected: SunCertPathBuilderException: unable to find valid certification path to requested target
cert for another hostname -> rejected: CertificateException: No subject alternative names matching IP address 127.0.0.1 found
mTLS, client has no cert  -> rejected: SSLHandshakeException: (certificate_required) Received fatal alert: certificate_required
mTLS, client presents cert -> 200 "hello CN=order-service"
```

Each line maps to a production incident you will see:

| Error | Real cause | Correct fix | Wrong fix |
|---|---|---|---|
| `PKIX path building failed` / `unable to find valid certification path` | Private CA or self-signed cert not in the trust store; missing intermediate in the server chain | Add the CA to a dedicated trust store; make the server send the full chain | A "trust all" `TrustManager` |
| `No subject alternative names matching ...` | Calling by IP or an alias not in the SAN | Call the right hostname or reissue the cert with that SAN | Disabling hostname verification |
| `certificate_required` / `bad_certificate` | mTLS: client sent no cert, or one the server does not trust | Configure the client key store; trust the client's CA on the server | Turning off client auth |
| `PKIX ... validity check failed` | Expired certificate | Automated rotation and expiry alerts | Clock changes |

The "wrong fixes" are how man-in-the-middle vulnerabilities ship to production.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| TLS termination | **At the edge/LB:** simple, central cert management, L7 routing; plaintext inside | **End-to-end / re-encrypt / mTLS:** zero-trust, compliance; more certs and CPU, harder debugging |
| Internal service traffic | Plain HTTP inside a VPC: simple and fast | mTLS via a mesh: identity per service, encryption; operational complexity |
| HTTP/1.1 vs HTTP/2 | Simple, universal, easy to debug and to balance per request | Multiplexing and header compression; long-lived connections defeat L4 load balancing |
| HTTP/3 | Faster on lossy mobile networks, connection migration | UDP blocked on some networks; less mature tooling |
| 0-RTT | Saves one RTT on reconnect | Replayable; safe only for idempotent requests |
| Cache lifetime | Long `max-age`: fewer requests | Stale data; you need versioned URLs (`app.3f9c.js`) for invalidation |

## 9. Anti-patterns

- **A new HTTP client per request.** You lose connection reuse, pay handshakes and exhaust ports (section 4).
- **Trust-all `TrustManager` or `HostnameVerifier` returning true** "just for testing", which then ships.
- **No timeouts.** `HttpClient` has no request timeout by default; a hung server hangs your threads. Set connect and request timeouts on every call.
- **Certificates managed by hand,** with expiry tracked in a calendar.
- **Caching personal data in shared caches** (`public` on a user-specific response).
- **POST for reads** "because the query is long": it loses caching and safe retries. Consider `QUERY` (draft) or a saved-search resource.
- **Plaintext behind the load balancer** across untrusted networks (cross-AZ, cross-cloud) when compliance needs encryption in transit.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| HTTP client (JDK) | `java.net.http.HttpClient`: HTTP/2, async, one per app; set `connectTimeout` and per-request `timeout` |
| HTTP client (Spring) | `RestClient` (sync) or `WebClient` (reactive) over a pooled `ClientHttpRequestFactory` (JDK, Apache HttpClient 5, Jetty, Reactor Netty) |
| Declarative clients | Spring `@HttpExchange` interfaces, OpenFeign |
| Server TLS (Spring Boot) | `server.ssl.*` or **SSL bundles** (`spring.ssl.bundle.pem.*`), which support hot reload |
| Client TLS (Spring Boot) | SSL bundles applied to `RestClient.Builder` with `ClientHttpRequestFactorySettings` |
| HTTP/2 | `server.http2.enabled=true` (needs TLS for browsers) |
| Compression | `server.compression.enabled=true` |
| Caching | `ResponseEntity.ok().eTag(...).cacheControl(CacheControl.maxAge(...))`, `ShallowEtagHeaderFilter` |
| Debug TLS | `-Djavax.net.debug=ssl:handshake`, `openssl s_client -connect host:443 -servername host`, `keytool -list -cacerts` |
| Cert automation | cert-manager (Kubernetes), AWS ACM, Let's Encrypt (ACME), HashiCorp Vault PKI |

## 11. Design Checklist

- [ ] TLS 1.2+ everywhere, TLS 1.3 preferred; weak ciphers disabled
- [ ] Clear diagram of where TLS terminates and which hops are plaintext
- [ ] Certificates issued and rotated automatically, with expiry alerts
- [ ] mTLS or signed tokens between services if the network is not trusted
- [ ] One shared, pooled HTTP client per downstream, with connect and request timeouts
- [ ] Idempotent methods used correctly; idempotency keys for retried POSTs
- [ ] `Cache-Control` set deliberately on every response (including `no-store` for sensitive data)
- [ ] Compression enabled for text, with a minimum size
- [ ] HSTS (`Strict-Transport-Security`) on public sites

## 12. Code Examples

| Package | Scenario |
|---|---|
| [`handshake`](src/main/java/com/sysdesign/http/handshake) | Round-trip model for HTTP, TLS 1.2/1.3, 0-RTT and HTTP/3 |
| [`reuse`](src/main/java/com/sysdesign/http/reuse) | Keep-alive vs a new connection per request, measured on a real server |
| [`caching`](src/main/java/com/sysdesign/http/caching) | ETag, `Cache-Control`, 304 Not Modified |
| [`compression`](src/main/java/com/sysdesign/http/compression) | gzip on text vs already-compressed data |
| [`tls`](src/main/java/com/sysdesign/http/tls) | Self-signed certs via `keytool`, HTTPS server, trust store, hostname verification, mTLS |

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl http-https-tls
java -cp http-https-tls/target/classes com.sysdesign.http.HttpDemo
```

The TLS scenario calls the JDK's `keytool` to create throwaway certificates in a temp folder.

---

## 13. Interview Questions

1. **What happens when you type a URL and press Enter?**
   DNS lookup (cached at browser, OS, resolver) → TCP handshake → TLS handshake (SNI, certificate check, key exchange, ALPN) → HTTP request → server (LB, app, DB) → response → rendering, with more requests for assets over the same connection(s).

2. **How does TLS give confidentiality, integrity and authentication?**
   ECDHE agrees on session keys (with forward secrecy), AEAD ciphers encrypt and authenticate every record, and the server's certificate chain plus hostname check proves identity.

3. **TLS 1.2 vs TLS 1.3?**
   1.3 cuts the handshake to 1 RTT, removes weak algorithms (RSA key exchange, CBC, SHA-1), always gives forward secrecy, encrypts more of the handshake, and adds 0-RTT resumption.

4. **HTTP/1.1 vs HTTP/2 vs HTTP/3?**
   1.1: one request at a time per connection. 2: multiplexed binary streams on one TCP connection, but TCP loss stalls all streams. 3: QUIC over UDP with independent streams, built-in TLS 1.3 and connection migration.

5. **Where would you terminate TLS?**
   At the edge (CDN/LB) for simplicity and L7 features, then re-encrypt or use mTLS internally if the network is untrusted or compliance demands it. Pass-through only when the backend must see the client's TLS (e.g. client certs) and you don't need L7 routing.

6. **What is mTLS and when do you use it?**
   Both sides present certificates. Use it for service-to-service authentication in zero-trust networks; a service mesh automates issuance and rotation.

7. **Why are idempotent methods important?**
   Clients and proxies retry on timeouts. GET/PUT/DELETE are safe to retry; POST needs an idempotency key or it can duplicate side effects.

8. **How do ETags work, and what else are they used for?**
   The server fingerprints a representation. Clients send `If-None-Match` to get 304 instead of the full body, and `If-Match` on writes to prevent lost updates (412 on mismatch).

9. **A Java client gets "PKIX path building failed". What do you do?**
   Find out which CA signed the server cert (`openssl s_client`). Check the server sends the full chain. If it's a private CA, add it to a dedicated trust store for that client. Never install a trust-all manager.

10. **Why reuse HTTP connections, and what goes wrong if you don't?**
    Every new connection costs 1–3 RTTs and CPU for TLS, and closed sockets linger in TIME_WAIT, which can exhaust ephemeral ports under load.

---

## 14. References

- Ilya Grigorik, *High Performance Browser Networking* (free online: hpbn.co), chapters on TCP, TLS and HTTP/2
- RFC 9110 (HTTP Semantics), RFC 9111 (HTTP Caching), RFC 9113 (HTTP/2), RFC 9114 (HTTP/3), RFC 8446 (TLS 1.3)
- MDN Web Docs, *HTTP caching* and *HTTP headers*
- Cloudflare blog, *A detailed look at RFC 8446 (a.k.a. TLS 1.3)*
- Spring Boot reference, *SSL* (SSL bundles): https://docs.spring.io/spring-boot/reference/features/ssl.html
- JDK `java.net.http` documentation
