package com.sysdesign.proxy;

import com.sysdesign.proxy.ReverseProxy.Config;
import com.sysdesign.proxy.ReverseProxy.Route;
import com.sysdesign.proxy.cache.ResponseCache;
import com.sysdesign.proxy.ratelimit.TokenBucket;
import com.sysdesign.proxy.upstream.Upstream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sysdesign.proxy.ProxyDemo.get;
import static org.junit.jupiter.api.Assertions.*;

class ProxyTest {

    private Upstream a, b, cached;
    private ReverseProxy proxy;
    private HttpClient client;

    @BeforeEach
    void start() throws Exception {
        a = new Upstream("a");
        b = new Upstream("b");
        cached = new Upstream("cached");
        cached.setCacheMaxAgeSeconds(60);
        proxy = new ReverseProxy(new Config(List.of(
                new Route("/svc", List.of(a.uri(), b.uri()), true),
                new Route("/svc/special", List.of(cached.uri()), false),
                new Route("/cat", List.of(cached.uri()), true)), Duration.ofMillis(300), 3, 1));
        client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    }

    @AfterEach
    void stop() {
        client.close();
        proxy.close();
        a.close();
        b.close();
        cached.close();
    }

    @Test
    void longestPrefixWinsAndPrefixIsStripped() throws Exception {
        assertTrue(get(client, proxy.uri(), "/svc/x?q=1", "k1").body().contains("path=/x?q=1"));
        assertTrue(get(client, proxy.uri(), "/svc/special/y", "k2").body().contains("service=cached path=/svc/special/y"));
        assertEquals(404, get(client, proxy.uri(), "/nope", "k3").statusCode());
    }

    @Test
    void balancesEveryRequestOnOneConnection() throws Exception {
        for (int i = 0; i < 6; i++) {
            get(client, proxy.uri(), "/svc/" + i, "k" + i);
        }
        assertEquals(3, a.hits());
        assertEquals(3, b.hits());
    }

    @Test
    void forwardingHeadersAddedHopByHopAndServerRemoved() throws Exception {
        HttpResponse<String> r = client.send(HttpRequest.newBuilder(proxy.uri().resolve("/svc/1"))
                .header("X-Forwarded-For", "203.0.113.9").header("Keep-Alive", "timeout=99").header("X-Request-Id", "req-1").build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(r.body().contains("x-forwarded-for=203.0.113.9, 127.0.0.1"), r.body());
        assertTrue(r.body().contains("x-request-id=req-1"));
        assertTrue(r.body().contains("keep-alive-header=null"));
        assertTrue(r.headers().firstValue("Server").isEmpty());
        assertEquals("req-1", r.headers().firstValue("X-Request-Id").orElseThrow());
    }

    @Test
    void cacheServesRepeatsAndCoalescesConcurrentMisses() throws Exception {
        List<Future<HttpResponse<String>>> calls = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 30; i++) {
                int n = i;
                calls.add(pool.submit(() -> get(client, proxy.uri(), "/cat/top", "c" + n)));
            }
        }
        for (Future<HttpResponse<String>> f : calls) {
            assertEquals(200, f.get().statusCode());
        }
        assertEquals(1, cached.hits());
        assertEquals("HIT", get(client, proxy.uri(), "/cat/top", "z").headers().firstValue("X-Cache").orElseThrow());
    }

    @Test
    void coalescingRunsOneFetchForConcurrentCallers() throws Exception {
        ResponseCache cache = new ResponseCache(System::nanoTime);
        AtomicInteger fetches = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        List<Future<ResponseCache.Lookup>> lookups = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 10; i++) {
                lookups.add(pool.submit(() -> cache.get("k", () -> {
                    fetches.incrementAndGet();
                    release.await();
                    return new ResponseCache.Entry(200, null, "max-age=60", new byte[0], cache.expiresAt("max-age=60"));
                })));
            }
            Thread.sleep(100);
            release.countDown();
        }
        for (Future<ResponseCache.Lookup> f : lookups) {
            assertEquals(200, f.get().entry().status());
        }
        assertEquals(1, fetches.get());
        assertEquals(0, cache.expiresAt("private, max-age=60"));
        assertEquals(0, cache.expiresAt("no-store"));
    }

    @Test
    void tokenBucketAllowsBurstThenSustainedRate() {
        long[] now = {0};
        TokenBucket bucket = new TokenBucket(3, 1, () -> now[0]);
        assertTrue(bucket.tryAcquire());
        assertTrue(bucket.tryAcquire());
        assertTrue(bucket.tryAcquire());
        assertFalse(bucket.tryAcquire());
        assertEquals(1, bucket.secondsUntilNextToken());
        now[0] += 1_000_000_000L;
        assertTrue(bucket.tryAcquire());
        assertFalse(bucket.tryAcquire());
    }

    @Test
    void proxyRateLimitsPerKey() throws Exception {
        int limited = 0;
        for (int i = 0; i < 5; i++) {
            limited += get(client, proxy.uri(), "/svc/1", "same").statusCode() == 429 ? 1 : 0;
        }
        assertEquals(2, limited, "burst of 3");
        assertEquals(200, get(client, proxy.uri(), "/svc/1", "other").statusCode());
    }

    @Test
    void retriesIdempotentOnDeadUpstreamAndMapsFailures() throws Exception {
        a.close();
        for (int i = 0; i < 4; i++) {
            assertEquals(200, get(client, proxy.uri(), "/svc/" + i, "r" + i).statusCode());
        }
        int posts502 = 0;
        for (int i = 0; i < 2; i++) {
            HttpResponse<String> post = client.send(HttpRequest.newBuilder(proxy.uri().resolve("/svc/orders"))
                    .header("X-Api-Key", "p" + i).POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
            posts502 += post.statusCode() == 502 ? 1 : 0;
        }
        assertEquals(1, posts502, "the POST routed to the dead upstream fails, it is not retried");

        b.setDelayMillis(1000);
        assertEquals(504, get(client, proxy.uri(), "/svc/slow", "t").statusCode());
    }
}
