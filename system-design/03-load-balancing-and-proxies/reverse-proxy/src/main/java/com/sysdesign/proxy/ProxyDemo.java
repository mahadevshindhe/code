package com.sysdesign.proxy;

import com.sysdesign.proxy.ReverseProxy.Config;
import com.sysdesign.proxy.ReverseProxy.Route;
import com.sysdesign.proxy.upstream.Upstream;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Runs every reverse proxy scenario against real local servers. */
public class ProxyDemo {

    public static void main(String[] args) throws Exception {
        try (Upstream orders1 = new Upstream("orders-1"); Upstream orders2 = new Upstream("orders-2");
             Upstream users = new Upstream("users-1"); Upstream catalog = new Upstream("catalog-1");
             HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            catalog.setCacheMaxAgeSeconds(5);
            Config config = new Config(List.of(
                    new Route("/api/orders", List.of(orders1.uri(), orders2.uri()), true),
                    new Route("/api/users", List.of(users.uri()), true),
                    new Route("/api/catalog", List.of(catalog.uri()), true)),
                    Duration.ofMillis(500), 5, 1);
            try (ReverseProxy proxy = new ReverseProxy(config)) {
                URI base = proxy.uri();
                routing(client, base, orders1, orders2);
                headers(client, base);
                caching(client, base, catalog);
                rateLimiting(client, base);
                failures(client, base, orders1, users);
            }
        }
    }

    static void routing(HttpClient client, URI base, Upstream o1, Upstream o2) throws Exception {
        header("1. Path routing and per-request balancing");
        System.out.println("GET /api/orders/42 -> " + get(client, base, "/api/orders/42", null).body());
        System.out.println("GET /api/users/7   -> " + get(client, base, "/api/users/7", null).body());
        HttpResponse<String> none = get(client, base, "/admin", null);
        System.out.println("GET /admin         -> " + none.statusCode() + " " + none.body());
        int before1 = o1.hits(), before2 = o2.hits();
        for (int i = 0; i < 10; i++) {
            get(client, base, "/api/orders/" + i, null);
        }
        System.out.printf("10 requests on ONE kept-alive client connection -> orders-1: %d, orders-2: %d (L7 balances requests)%n",
                o1.hits() - before1, o2.hits() - before2);
    }

    static void headers(HttpClient client, URI base) throws Exception {
        header("2. What the proxy adds, removes and hides");
        HttpRequest request = HttpRequest.newBuilder(base.resolve("/api/users/7"))
                .header("X-Api-Key", java.util.UUID.randomUUID().toString()).header("Keep-Alive", "timeout=99").header("X-Forwarded-For", "203.0.113.9").build();
        HttpResponse<String> r = client.send(request, HttpResponse.BodyHandlers.ofString());
        System.out.println("upstream saw: " + r.body().replace(" x-", "\n              x-").replace(" keep", "\n              keep"));
        System.out.println("client got Server header: " + r.headers().firstValue("Server").orElse("(none: upstream's 'Jetty(9.4.1) on host ip-10-0-3-17' hidden)")
                + ", X-Request-Id: " + r.headers().firstValue("X-Request-Id").orElseThrow());
    }

    static void caching(HttpClient client, URI base, Upstream catalog) throws Exception {
        header("3. Micro-cache with request coalescing (upstream says max-age=5)");
        List<Future<HttpResponse<String>>> burst = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i++) {
                burst.add(pool.submit(() -> get(client, base, "/api/catalog/popular", "ops-" + Thread.currentThread().threadId())));
            }
        }
        long misses = 0;
        for (Future<HttpResponse<String>> f : burst) {
            misses += f.get().headers().firstValue("X-Cache").orElse("").equals("MISS") ? 1 : 0;
        }
        System.out.printf("50 concurrent requests on a cold cache -> upstream hits: %d, MISS responses: %d%n", catalog.hits(), misses);
        for (int i = 0; i < 100; i++) {
            get(client, base, "/api/catalog/popular", "ops-" + i);
        }
        System.out.println("100 more requests within 5 s         -> upstream hits: " + catalog.hits());
    }

    static void rateLimiting(HttpClient client, URI base) throws Exception {
        header("4. Rate limiting per API key (burst 5, then 1 request/s)");
        StringBuilder statuses = new StringBuilder();
        String retryAfter = "";
        for (int i = 0; i < 8; i++) {
            HttpResponse<String> r = get(client, base, "/api/users/1", "free-tier-key");
            statuses.append(r.statusCode()).append(' ');
            retryAfter = r.headers().firstValue("Retry-After").orElse(retryAfter);
        }
        System.out.println("8 rapid requests -> " + statuses + " (Retry-After: " + retryAfter + " s)");
        System.out.println("another key is unaffected -> " + get(client, base, "/api/users/1", "other-key").statusCode());
    }

    static void failures(HttpClient client, URI base, Upstream orders1, Upstream users) throws Exception {
        header("5. Upstream failures");
        orders1.close();
        int ok = 0;
        for (int i = 0; i < 6; i++) {
            ok += get(client, base, "/api/orders/" + i, null).statusCode() == 200 ? 1 : 0;
        }
        System.out.println("orders-1 crashed; 6 GETs -> " + ok + " succeeded (connection refused, retried on orders-2)");
        HttpResponse<String> post = client.send(HttpRequest.newBuilder(base.resolve("/api/orders"))
                .header("X-Api-Key", java.util.UUID.randomUUID().toString()).POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> post2 = client.send(HttpRequest.newBuilder(base.resolve("/api/orders"))
                .header("X-Api-Key", java.util.UUID.randomUUID().toString()).POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
        System.out.println("2 POSTs (not retried, not idempotent) -> " + post.statusCode() + ", " + post2.statusCode()
                + "  [" + (post.statusCode() == 502 ? post.body() : post2.body()) + "]");
        users.setDelayMillis(2000);
        HttpResponse<String> slow = get(client, base, "/api/users/7", null);
        System.out.println("users-1 takes 2 s, proxy timeout 500 ms -> " + slow.statusCode() + " " + slow.body());
    }

    /** apiKey null = a fresh key per call, so only scenario 4 runs into the rate limiter. */
    static HttpResponse<String> get(HttpClient client, URI base, String path, String apiKey) throws Exception {
        String key = apiKey != null ? apiKey : java.util.UUID.randomUUID().toString();
        return client.send(HttpRequest.newBuilder(base.resolve(path)).header("X-Api-Key", key).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
