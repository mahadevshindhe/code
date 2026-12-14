package com.sysdesign.cdn;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CdnTest {

    @Test
    void cacheControlParsing() {
        CacheControl cc = CacheControl.parse("public, max-age=10, s-maxage=60, stale-while-revalidate=30, stale-if-error=600");
        assertEquals(new CacheControl(60, 30, 600, true), cc);
        assertEquals(10, CacheControl.parse("max-age=10").sharedTtlSeconds());
        assertFalse(CacheControl.parse("private, max-age=60").cacheable());
        assertFalse(CacheControl.parse("no-store").cacheable());
        assertFalse(CacheControl.parse("public").cacheable(), "no lifetime, nothing to cache");
        assertFalse(CacheControl.parse(null).cacheable());
        assertFalse(CacheControl.parse("max-age=abc").cacheable());
    }

    @Test
    void cacheKeyNormalization() {
        assertEquals("shop.example.com/p/1?a=1&b=2", CacheKey.of("https://SHOP.example.com/p/1?b=2&utm_source=x&a=1&fbclid=z"));
        assertEquals("shop.example.com/p/1", CacheKey.of("https://shop.example.com/p/1?utm_medium=email"));
        assertNotEquals(CacheKey.raw("https://s.com/p?a=1&b=2"), CacheKey.raw("https://s.com/p?b=2&a=1"));
        assertTrue(CdnDemo.articleHitRatio(false) < 0.2);
        assertTrue(CdnDemo.articleHitRatio(true) > 0.99);
    }

    @Test
    void originShieldCutsOriginTraffic() {
        CdnDemo.OffloadResult direct = CdnDemo.offload(false);
        CdnDemo.OffloadResult shielded = CdnDemo.offload(true);
        assertEquals(direct.edgeHitRatio(), shielded.edgeHitRatio(), 1e-9, "the shield doesn't change edge behavior");
        assertTrue(shielded.originRequests() * 2 < direct.originRequests());
    }

    @Test
    void staleWhileRevalidateAndStaleIfError() {
        List<String> t = CdnDemo.staleTimeline();
        assertTrue(t.get(0).contains("MISS"));
        assertTrue(t.get(1).contains("HIT"));
        assertTrue(t.get(2).contains("STALE (revalidating)"));
        assertTrue(t.get(3).contains("HIT"), "the background revalidation refreshed the entry");
        assertTrue(t.get(4).contains("STALE (origin error 503)"));
        assertTrue(t.get(5).contains("STALE (origin error 503)"));
        assertTrue(t.get(6).contains("502"), "past the stale-if-error window");
        assertTrue(t.get(7).endsWith("BYPASS") && t.get(8).endsWith("BYPASS"), "private responses are never stored");
    }

    @Test
    void purgeByUrlAndBySurrogateKey() {
        ManualClock clock = new ManualClock();
        Origin origin = new Origin()
                .publish("/a", "a", "s-maxage=100", "t1")
                .publish("/b", "b", "s-maxage=100", "t1", "t2")
                .publish("/c", "c", "s-maxage=100", "t2");
        EdgeCache edge = new EdgeCache("pop", origin, clock);
        List.of("/a", "/b", "/c").forEach(p -> edge.get("https://x.com" + p));
        assertTrue(edge.purge("https://x.com/a"));
        assertFalse(edge.purge("https://x.com/a"));
        assertEquals(2, edge.purgeTag("t2"));
        assertEquals(0, edge.cachedKeys().size());
        assertEquals("MISS", edge.get("https://x.com/b").cacheStatus());
        assertEquals(4, origin.requests());
    }

    @Test
    void signedUrls() {
        assertArrayEquals(new int[]{200, 403, 403}, CdnDemo.signedStatuses());
        UrlSigner signer = new UrlSigner("k".getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        String url = signer.sign("https://v.com/premium/x.mp4", now.plusSeconds(60));
        assertTrue(signer.verify(url, now));
        assertFalse(signer.verify(url.replace("expires=", "expires=9"), now), "extending the expiry breaks the signature");
        assertFalse(signer.verify("https://v.com/premium/x.mp4", now));
        assertFalse(new UrlSigner("other".getBytes(StandardCharsets.UTF_8)).verify(url, now));
        assertEquals(CacheKey.of("https://v.com/premium/x.mp4"), CacheKey.of(url), "all signed variants share one cache entry");
    }
}
