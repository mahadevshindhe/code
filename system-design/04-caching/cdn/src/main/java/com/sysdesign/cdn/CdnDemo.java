package com.sysdesign.cdn;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Runs every CDN scenario in order. */
public class CdnDemo {

    public static void main(String[] args) {
        tieredCaching();
        cacheKeys();
        staleContent();
        invalidation();
        signedUrls();
    }

    public record OffloadResult(double edgeHitRatio, long originRequests, double offload) {
    }

    /** 200,000 requests over one hour, Zipf over 5,000 pages, spread over 20 PoPs; TTL 300 s. */
    public static OffloadResult offload(boolean shield) {
        ManualClock clock = new ManualClock();
        Origin origin = new Origin().defaultCacheControl("public, s-maxage=300");
        Upstream parent = shield ? new EdgeCache("shield", origin, clock) : origin;
        List<EdgeCache> pops = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            pops.add(new EdgeCache("pop-" + i, parent, clock));
        }
        int[] pages = zipf(5_000, 1.0, 200_000, 11);
        Random rnd = new Random(5);
        for (int page : pages) {
            clock.advance(Duration.ofMillis(18));
            pops.get(rnd.nextInt(pops.size())).get("https://shop.example.com/p/" + page);
        }
        long hits = pops.stream().mapToLong(EdgeCache::hits).sum();
        return new OffloadResult((double) hits / pages.length, origin.requests(), 1 - (double) origin.requests() / pages.length);
    }

    static void tieredCaching() {
        header("1. Origin offload: 200,000 requests/hour over 20 PoPs, 5,000 pages, s-maxage=300");
        for (boolean shield : new boolean[]{false, true}) {
            OffloadResult r = offload(shield);
            System.out.printf("%-26s edge hit ratio %5.1f%%   origin requests %,6d   offload %5.1f%%%n",
                    shield ? "PoPs -> origin shield" : "PoPs -> origin directly", 100 * r.edgeHitRatio(), r.originRequests(), 100 * r.offload());
        }
    }

    /** Hit ratio for 1,000 requests to one article, each with random tracking parameters in random order. */
    public static double articleHitRatio(boolean normalize) {
        ManualClock clock = new ManualClock();
        EdgeCache edge = new EdgeCache("pop", new Origin(), clock, normalize ? CacheKey::of : CacheKey::raw, null, null);
        Random rnd = new Random(3);
        String[] sources = {"newsletter", "twitter", "facebook", "partner"};
        for (int i = 0; i < 1_000; i++) {
            List<String> params = new ArrayList<>(List.of("lang=en", "utm_source=" + sources[rnd.nextInt(4)], "utm_campaign=c" + rnd.nextInt(50)));
            if (rnd.nextBoolean()) {
                params.add("fbclid=" + Long.toHexString(rnd.nextLong()));
            }
            java.util.Collections.shuffle(params, rnd);
            edge.get("https://News.Example.com/articles/42?" + String.join("&", params));
        }
        return (double) edge.hits() / 1_000;
    }

    static void cacheKeys() {
        header("2. Cache key: 1,000 visits to one article via links with tracking parameters");
        System.out.printf("key = URL as sent          -> hit ratio %5.1f%%%n", 100 * articleHitRatio(false));
        System.out.printf("key = normalized URL       -> hit ratio %5.1f%%  (sorted params, utm_*/fbclid dropped, host lowercased)%n", 100 * articleHitRatio(true));
    }

    /** The timeline of section 3, as (time, status) lines. */
    public static List<String> staleTimeline() {
        ManualClock clock = new ManualClock();
        Origin origin = new Origin()
                .publish("/home", "home v1", "public, max-age=10, s-maxage=60, stale-while-revalidate=30, stale-if-error=600")
                .publish("/account", "your orders", "private, max-age=60");
        EdgeCache edge = new EdgeCache("pop", origin, clock);
        List<String> out = new ArrayList<>();
        int[] at = {0, 30, 70, 75, 200, 700, 900};
        int prev = 0;
        for (int t : at) {
            clock.advance(Duration.ofSeconds(t - prev));
            prev = t;
            if (t == 200) {
                origin.setDown(true);
            }
            Response r = edge.get("https://site.example.com/home");
            out.add(String.format("t=%3ds %-40s %d %s", t, r.cacheStatus(), r.status(), r.body()));
        }
        origin.setDown(false);
        for (int i = 0; i < 2; i++) {
            out.add("/account (private) -> " + edge.get("https://site.example.com/account").cacheStatus());
        }
        out.add(String.format("origin requests: %d, background revalidations: %d", origin.requests(), edge.backgroundRevalidations()));
        return out;
    }

    static void staleContent() {
        header("3. Cache-Control: s-maxage=60, stale-while-revalidate=30, stale-if-error=600 (origin dies at t=200 s)");
        staleTimeline().forEach(System.out::println);
    }

    static void invalidation() {
        header("4. Invalidation: purge by URL, by surrogate key, or never (versioned assets)");
        ManualClock clock = new ManualClock();
        Origin origin = new Origin()
                .publish("/p/42", "product 42", "public, s-maxage=86400", "product-42")
                .publish("/c/shoes", "shoes incl. 42", "public, s-maxage=86400", "product-42", "category-shoes")
                .publish("/", "home incl. 42", "public, s-maxage=86400", "product-42", "home")
                .publish("/p/7", "product 7", "public, s-maxage=86400", "product-7")
                .publish("/static/app.3f9a1c.js", "bundle", "public, max-age=31536000, immutable");
        List<EdgeCache> pops = List.of(new EdgeCache("fra", origin, clock), new EdgeCache("iad", origin, clock), new EdgeCache("sin", origin, clock));
        for (EdgeCache pop : pops) {
            for (String p : List.of("/p/42", "/c/shoes", "/", "/p/7", "/static/app.3f9a1c.js")) {
                pop.get("https://shop.example.com" + p);
            }
        }
        System.out.println("price of product 42 changes; it appears on 3 pages, cached in 3 PoPs");
        int byUrl = pops.stream().mapToInt(p -> p.purge("https://shop.example.com/p/42") ? 1 : 0).sum();
        System.out.printf("purge URL /p/42           -> %d objects removed; /c/shoes and / still show the old price%n", byUrl);
        int byTag = pops.stream().mapToInt(p -> p.purgeTag("product-42")).sum();
        System.out.printf("purge tag product-42      -> %d more objects removed across all PoPs; product 7 untouched: %s%n",
                byTag, pops.getFirst().cachedKeys().contains("shop.example.com/p/7"));
        System.out.println("new deploy                -> HTML now references /static/app.8b2e07.js: a new URL, nothing to purge, old bundle ages out");
    }

    /** [valid, tampered, expired] statuses for a signed video URL. */
    public static int[] signedStatuses() {
        ManualClock clock = new ManualClock();
        UrlSigner signer = new UrlSigner("cdn-shared-secret".getBytes(StandardCharsets.UTF_8));
        Origin origin = new Origin().publish("/premium/ep1.mp4", "video bytes", "public, s-maxage=3600");
        EdgeCache edge = new EdgeCache("pop", origin, clock, CacheKey::of, signer, "/premium/");
        String url = signer.sign("https://video.example.com/premium/ep1.mp4", clock.instant().plus(Duration.ofMinutes(5)));
        int ok = edge.get(url).status();
        int tampered = edge.get(url.replace("ep1", "ep2")).status();
        clock.advance(Duration.ofMinutes(6));
        int expired = edge.get(url).status();
        return new int[]{ok, tampered, expired};
    }

    static void signedUrls() {
        header("5. Signed URLs: HMAC(path | expiry) checked at the edge");
        int[] s = signedStatuses();
        System.out.printf("valid link -> %d   path changed to ep2 -> %d   same link 6 min later (5 min expiry) -> %d%n", s[0], s[1], s[2]);
    }

    static int[] zipf(int keys, double s, int length, long seed) {
        double[] cdf = new double[keys];
        double sum = 0;
        for (int i = 0; i < keys; i++) {
            sum += 1 / Math.pow(i + 1, s);
            cdf[i] = sum;
        }
        Random rnd = new Random(seed);
        int[] out = new int[length];
        for (int i = 0; i < length; i++) {
            int idx = Arrays.binarySearch(cdf, rnd.nextDouble() * sum);
            out[i] = idx >= 0 ? idx : Math.min(-idx - 1, keys - 1);
        }
        return out;
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
