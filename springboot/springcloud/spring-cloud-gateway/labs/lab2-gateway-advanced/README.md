# Lab 2 – Gateway advanced

YAML and Java routes side by side, body rewriting, and a custom filter.
Start the upstream and this lab as described in the [quick start](../../README.md#quick-start).

## YAML routes

[application.yml](src/main/resources/application.yml) defines a WebSocket route and a catch-all.

```bash
curl -i localhost:8080/get
```

- **Default filters** add `X-Response-Default-Foo` and prefix the path, so the upstream sees `/httpbin/get`. They apply
  only to routes defined in configuration. Java DSL routes must add their own filters.
- **`lb://httpbin`** is resolved by Spring Cloud LoadBalancer. Its instances come from
  `spring.cloud.discovery.client.simple`. Add a second `uri` there to balance across two upstreams, or use a real
  registry such as Eureka.
- **The catch-all** has order 10000, so every more specific route is tried first.

## Java routes

Defined in [RouteConfig.java](src/main/java/com/example/gateway/advanced/RouteConfig.java). Send these to `/post`:

| `Host` header | Body sent | Result |
|---|---|---|
| `www.readbody.org` | `hi` | Matches on the body. Anything else falls through to the catch-all |
| `www.rewriterequestupper.org` | `hello` | Upstream receives `HELLOHELLO` |
| `www.rewriterequestobj.org` | `hello` | Upstream receives `{"message":"HELLO"}` |
| `www.rewriteresponseupper.org` | `hello` | The whole reply is upper-cased |
| `www.rewriteresponseobj.org` | `hello` | JSON reply reduced to plain text `hello` |
| `www.rewriteemptyresponse.org` | send to `/post/empty` | Empty reply replaced by `emptybody` |
| `www.rewriteresponsewithfailsupplier.org` | send to `/post/empty` | Empty reply turned into a 500 |

```bash
curl -i -H "Host: www.rewriterequestobj.org" -H "Content-Type: text/plain" -d hello localhost:8080/post
curl -i -X POST -H "Host: www.rewriteemptyresponse.org" localhost:8080/post/empty
```

Reading or rewriting a body holds all of it in memory. Avoid these filters on routes with large or streaming payloads.

Three more:

```bash
curl -i -H "Host: www.abc.org" localhost:8080/anything/png    # host AND path predicate
curl -i localhost:8080/image/webp                             # X-AnotherHeader: baz
curl localhost:8080/testfun                                   # answered by the gateway itself
```

## Custom filter: throttling

[ThrottleGatewayFilter](src/main/java/com/example/gateway/advanced/ThrottleGatewayFilter.java) allows one request every
10 seconds:

```bash
curl -i -H "Host: www.throttle.org" localhost:8080/get    # 200
curl -i -H "Host: www.throttle.org" localhost:8080/get    # 429
```

A `GatewayFilter` either calls `chain.filter(exchange)` to continue or completes the response itself. This one keeps a
single in-memory bucket shared by all callers. For limits per user or across several gateway instances, use the Redis
limiter from [Lab 1](../lab1-gateway-basics/README.md#6-rate-limiting).

## Secure headers profile

```bash
java -jar lab2-gateway-advanced/target/lab2-gateway-advanced-1.0.0-SNAPSHOT.jar --spring.profiles.active=secureheaders
curl -i localhost:8080/get
```

The reply gains headers such as `X-Content-Type-Options` and `Permissions-Policy`, while `X-Frame-Options` is switched
off for the route. The profile's route list **replaces** the one in `application.yml`, because Spring Boot does not merge
lists, so `/echo` has no WebSocket route in this profile.

## Actuator and metrics

Actuator runs on its own port, 8081, and is read-only:

```bash
curl localhost:8081/actuator/gateway/routes
curl localhost:8081/actuator/metrics/spring.cloud.gateway.requests    # appears after the first routed request
```

## Tests

`mvn -pl lab2-gateway-advanced -am test` from `labs/`.
