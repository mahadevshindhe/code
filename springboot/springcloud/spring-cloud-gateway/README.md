# Spring Cloud Gateway

Notes and runnable labs, based on two reference projects and ported to current versions:

| Lab | Based on | Covers |
|---|---|---|
| [Lab 1 – Gateway basics](labs/lab1-gateway-basics/README.md) | [spring-cloud-samples/spring-cloud-gateway-sample](https://github.com/spring-cloud-samples/spring-cloud-gateway-sample) | Path/host routing, path rewriting, circuit breaker and fallback, Redis rate limiting, security, WebSocket |
| [Lab 2 – Gateway advanced](labs/lab2-gateway-advanced/README.md) | [spring-cloud/spring-cloud-gateway sample module](https://github.com/spring-cloud/spring-cloud-gateway/tree/main/spring-cloud-gateway-sample) | YAML routes, default filters, `lb://`, body predicates, request/response body rewriting, custom filter, secure headers, metrics |

## Versions

| Component | Version |
|---|---|
| Java | 25 |
| Spring Boot | 4.2.1 |
| Spring Cloud | 2026.0.1 |
| Spring Cloud Gateway | 5.1.1 (from the Spring Cloud BOM) |

## How a request flows

```mermaid
flowchart LR
    C[Client] --> HM["Handler mapping<br/>evaluates predicates, in route order"]
    HM -->|no match| N[404]
    HM -->|first match| PRE["Filters: pre phase<br/>rewrite, authenticate, limit"]
    PRE --> U[Upstream service]
    U --> POST["Filters: post phase<br/>headers, body rewriting"]
    POST --> C
    PRE -.->|limit, timeout| X["429 / 504 / fallback"]
    X -.-> C
```

- **Route**: an id, a target URI, predicates and filters.
- **Predicate**: decides whether a request belongs to the route (`Path`, `Host`, body...).
- **Filter**: changes the request before it is forwarded, or the response on its way back.
- **Order**: the lowest `order` is tried first, and the first matching route wins. Catch-all routes need a high order.

Routes can be written in Java (`RouteLocatorBuilder`, Lab 1) or in YAML (Lab 2). YAML suits simple, configurable
routes. Java is needed when a predicate or filter takes a lambda, such as `readBody` or `modifyResponseBody`.

## Quick start

You need JDK 25 and Maven. The labs use a small local [httpbin stand-in](labs/httpbin-upstream) as the service behind
the gateway, so no internet access is needed once Maven has downloaded the dependencies.

```bash
cd labs
mvn package                                # builds everything and runs the tests

# terminal 1: the upstream, on port 5000
mvn -pl httpbin-upstream spring-boot:run

# terminal 2: one of the labs, on port 8080
java -jar lab1-gateway-basics/target/lab1-gateway-basics-1.0.0-SNAPSHOT.jar
java -jar lab2-gateway-advanced/target/lab2-gateway-advanced-1.0.0-SNAPSHOT.jar

# terminal 3
curl localhost:8080/get
```

The upstream echoes the method, URI, headers and body it received, which shows what the gateway really forwarded.

Run Maven with `JAVA_HOME` pointing at JDK 25 (`mvn -v` shows which one it uses). In PowerShell, type `curl.exe`
rather than `curl`.

## What changed from the reference projects

| Reference | Here | Why |
|---|---|---|
| `spring-cloud-starter-gateway` | `spring-cloud-starter-gateway-server-webflux` | Gateway 5 has separate WebFlux and Web MVC servers |
| `spring.cloud.gateway.routes` (older tutorials) | `spring.cloud.gateway.server.webflux.routes` | The old prefix is not read by Gateway 5 |
| `http.httpBasic().and().csrf()...` | Lambda DSL | `and()` was removed from Spring Security |
| `management.endpoint.gateway.enabled=true` | `management.endpoint.gateway.access=read-only` | Routes can be viewed but not changed over HTTP |
| All actuator endpoints exposed | `health`, `gateway`, `metrics` | Smaller attack surface |
| `org.isomorphism:token-bucket` | Bucket4j | Maintained, and also used by Gateway itself |
| Kotlin DSL route (`AdditionalRoutes.kt`) | Not ported | Same shape as the `host_and_path` route in Lab 2 |
| Calls to httpbin.org | Local upstream | Repeatable tests that work offline |

## Further reading

- [Gateway WebFlux reference](https://docs.spring.io/spring-cloud-gateway/reference/spring-cloud-gateway-server-webflux.html)
- [Spring Cloud release trains](https://spring.io/projects/spring-cloud)
