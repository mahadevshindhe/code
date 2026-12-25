# Lab 1 – Gateway basics

Seven routes written with the Java DSL in
[RouteConfig.java](src/main/java/com/example/gateway/basics/RouteConfig.java).
Start the upstream and this lab as described in the [quick start](../../README.md#quick-start).

| Route | Matches | Does |
|---|---|---|
| `path_route` | `/get` | Forwards unchanged |
| `host_route` | `Host: *.myhost.org` | Forwards unchanged |
| `rewrite_route` | `Host: *.rewrite.org` | `/foo/x` becomes `/x` |
| `circuitbreaker_route` | `Host: *.circuitbreaker.org` | Slow upstream gives 504 |
| `circuitbreaker_fallback_route` | `Host: *.circuitbreakerfallback.org` | Slow upstream gives the fallback |
| `limit_route` | `Host: *.limited.org` and `/anything/**` | Login required, 1 request/s with bursts of 2 |
| `websocket_route` | `/echo` | Proxies WebSocket traffic |

## Try it

### 1–3. Routing and rewriting

```bash
curl localhost:8080/get
curl -H "Host: www.myhost.org" localhost:8080/headers
curl -H "Host: www.rewrite.org" localhost:8080/foo/get    # "uri" in the reply is /get
curl -i localhost:8080/headers                            # no route matches: 404
```

### 4–5. Circuit breaker

`/delay/3` makes the upstream wait 3 seconds. The Resilience4j time limiter gives up after its default of 1 second.

```bash
curl -i -H "Host: www.circuitbreaker.org" localhost:8080/delay/3          # 504
curl -i -H "Host: www.circuitbreakerfallback.org" localhost:8080/delay/3  # 200, This is a fallback
```

`forward:/circuitbreakerfallback` is handled inside the gateway by
[FallbackController](src/main/java/com/example/gateway/basics/FallbackController.java). Each route has its own breaker
name, because breakers with the same name share their state.

### 6. Rate limiting

This route needs Redis on `localhost:6379`:

```bash
docker run --rm -p 6379:6379 redis:8
for i in 1 2 3 4 5; do
  curl -s -o /dev/null -w "%{http_code}\n" -u user:password -H "Host: www.limited.org" localhost:8080/anything/1
done
```

Expect a couple of `200`s and then `429`. Without `-u user:password` the answer is `401`.

- `RedisRateLimiter(1, 2)` means 1 token per second and a bucket of 2.
- Buckets are kept per user, because the default key resolver uses the authenticated principal.
- If Redis is unreachable, the limiter **lets requests through**. Monitor Redis if the limit matters.

### 7. WebSocket

```bash
npx wscat --connect ws://localhost:8080/echo    # whatever you type is echoed back
```

### Inspect the routes

```bash
curl localhost:8080/actuator/gateway/routes
```

## Tests

`mvn -pl lab1-gateway-basics -am test` from `labs/`. The tests start the upstream and an embedded Redis themselves, so
Docker is not needed.

## Before using this for real

- Replace the in-memory `user`/`password` account in
  [SecurityConfig](src/main/java/com/example/gateway/basics/SecurityConfig.java) with an identity provider, and use HTTPS.
- The gateway forwards the `Authorization` header to the upstream. Drop it with `removeRequestHeader("Authorization")`
  when the upstream does not need it.
- The demo password uses the lowest BCrypt strength to keep Basic auth cheap. Use at least the default for real ones.
- Protect the actuator endpoints or move them to a private port, as Lab 2 does.
