package com.sysdesign.proxy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sysdesign.proxy.cache.ResponseCache;
import com.sysdesign.proxy.ratelimit.TokenBucket;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A layer-7 reverse proxy, the core of NGINX, Envoy, Spring Cloud Gateway or an ingress controller:
 * route by path to a pool, balance every request, rewrite headers, cache, rate limit, and turn
 * upstream failures into 502/504.
 */
public final class ReverseProxy implements AutoCloseable {

    /** Requests whose path starts with {@code prefix} go to {@code upstreams}; stripPrefix turns /api/orders/1 into /1. */
    public record Route(String prefix, List<URI> upstreams, boolean stripPrefix) {
    }

    public record Config(List<Route> routes, Duration upstreamTimeout, int rateLimitBurst, double rateLimitPerSecond) {
    }

    private static final class ProxyError extends Exception {
        final int status;

        ProxyError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    /** Hop-by-hop headers describe one connection and must not be forwarded (RFC 9110 section 7.6.1). */
    private static final Set<String> HOP_BY_HOP = Set.of(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "te", "trailer", "transfer-encoding", "upgrade");
    /** Set by the HTTP client itself for the new hop. */
    private static final Set<String> RECOMPUTED = Set.of("host", "content-length", "expect");
    private static final Set<String> IDEMPOTENT = Set.of("GET", "HEAD", "PUT", "DELETE", "OPTIONS");

    private final Config config;
    private final HttpServer server;
    private final HttpClient client;
    private final List<Route> routesLongestFirst;
    private final Map<String, AtomicInteger> roundRobin = new ConcurrentHashMap<>();
    private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final ResponseCache cache = new ResponseCache(System::nanoTime);

    public ReverseProxy(Config config) throws IOException {
        this.config = config;
        this.routesLongestFirst = config.routes().stream()
                .sorted(Comparator.comparingInt((Route r) -> r.prefix().length()).reversed()).toList();
        this.client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofMillis(500)).build();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    public URI uri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void handle(HttpExchange exchange) throws IOException {
        String requestId = exchange.getRequestHeaders().getFirst("X-Request-Id");
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }
        exchange.getResponseHeaders().set("X-Request-Id", requestId);
        try {
            String clientIp = exchange.getRemoteAddress().getAddress().getHostAddress();
            String clientKey = exchange.getRequestHeaders().getFirst("X-Api-Key");
            TokenBucket bucket = buckets.computeIfAbsent(clientKey != null ? clientKey : clientIp,
                    k -> new TokenBucket(config.rateLimitBurst(), config.rateLimitPerSecond(), System::nanoTime));
            if (!bucket.tryAcquire()) {
                exchange.getResponseHeaders().set("Retry-After", String.valueOf(bucket.secondsUntilNextToken()));
                throw new ProxyError(429, "rate limit exceeded");
            }
            String path = exchange.getRequestURI().getRawPath();
            Route route = routesLongestFirst.stream().filter(r -> path.startsWith(r.prefix())).findFirst()
                    .orElseThrow(() -> new ProxyError(404, "no route for " + path));
            String rest = route.stripPrefix() ? path.substring(route.prefix().length()) : path;
            String query = exchange.getRequestURI().getRawQuery();
            String target = (rest.startsWith("/") ? rest : "/" + rest) + (query == null ? "" : "?" + query);

            String method = exchange.getRequestMethod();
            byte[] body = exchange.getRequestBody().readAllBytes();
            List<String> headers = forwardedHeaders(exchange, clientIp, requestId);

            ResponseCache.Lookup result;
            if (method.equals("GET")) {
                result = cache.get(route.prefix() + target, () -> forward(route, method, target, headers, body));
            } else {
                result = new ResponseCache.Lookup(forward(route, method, target, headers, body), false);
            }
            ResponseCache.Entry e = result.entry();
            exchange.getResponseHeaders().set("X-Cache", result.hit() ? "HIT" : "MISS");
            if (e.contentType() != null) {
                exchange.getResponseHeaders().set("Content-Type", e.contentType());
            }
            if (e.cacheControl() != null) {
                exchange.getResponseHeaders().set("Cache-Control", e.cacheControl());
            }
            // The upstream's Server header (software, version, host name) is deliberately not copied.
            send(exchange, e.status(), e.body());
        } catch (ProxyError p) {
            send(exchange, p.status, (p.status + " " + p.getMessage()).getBytes(StandardCharsets.UTF_8));
        } catch (Exception unexpected) {
            send(exchange, 500, "500 proxy error".getBytes(StandardCharsets.UTF_8));
        }
    }

    private List<String> forwardedHeaders(HttpExchange exchange, String clientIp, String requestId) {
        List<String> headers = new ArrayList<>();
        exchange.getRequestHeaders().forEach((name, values) -> {
            String lower = name.toLowerCase();
            if (!HOP_BY_HOP.contains(lower) && !RECOMPUTED.contains(lower) && !lower.startsWith("x-forwarded-") && !lower.equals("x-request-id")) {
                values.forEach(v -> {
                    headers.add(name);
                    headers.add(v);
                });
            }
        });
        // Append, don't overwrite: a chain of proxies builds "client, proxy1, proxy2".
        String priorXff = exchange.getRequestHeaders().getFirst("X-Forwarded-For");
        headers.addAll(List.of(
                "X-Forwarded-For", priorXff == null ? clientIp : priorXff + ", " + clientIp,
                "X-Forwarded-Host", String.valueOf(exchange.getRequestHeaders().getFirst("Host")),
                "X-Forwarded-Proto", "http",
                "X-Request-Id", requestId));
        return headers;
    }

    /** Per-request round robin; a connection failure on an idempotent request is retried once on the next upstream. */
    private ResponseCache.Entry forward(Route route, String method, String target, List<String> headers, byte[] body) throws ProxyError {
        int attempts = IDEMPOTENT.contains(method) ? Math.min(2, route.upstreams().size()) : 1;
        AtomicInteger counter = roundRobin.computeIfAbsent(route.prefix(), k -> new AtomicInteger());
        String lastError = "";
        for (int attempt = 0; attempt < attempts; attempt++) {
            URI upstream = route.upstreams().get(Math.floorMod(counter.getAndIncrement(), route.upstreams().size()));
            HttpRequest.Builder request = HttpRequest.newBuilder(upstream.resolve(target))
                    .timeout(config.upstreamTimeout())
                    .method(method, body.length == 0 ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
            for (int i = 0; i < headers.size(); i += 2) {
                request.header(headers.get(i), headers.get(i + 1));
            }
            try {
                HttpResponse<byte[]> response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
                String cacheControl = response.headers().firstValue("Cache-Control").orElse(null);
                return new ResponseCache.Entry(response.statusCode(), response.headers().firstValue("Content-Type").orElse(null),
                        cacheControl, response.body(), cache.expiresAt(cacheControl));
            } catch (HttpTimeoutException e) {
                // Not retried: the upstream may still be working on it, and retrying a slow service adds load.
                throw new ProxyError(504, "upstream " + upstream + " did not answer within " + config.upstreamTimeout().toMillis() + " ms");
            } catch (IOException e) {
                lastError = "upstream " + upstream + " unreachable";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ProxyError(503, "interrupted");
            }
        }
        throw new ProxyError(502, lastError);
    }

    private static void send(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    @Override
    public void close() {
        server.stop(0);
        client.close();
    }
}
