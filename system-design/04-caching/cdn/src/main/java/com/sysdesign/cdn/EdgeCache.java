package com.sysdesign.cdn;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * One CDN cache: an edge PoP, or a mid-tier origin shield when other caches use it as their upstream.
 * Honors s-maxage/max-age, stale-while-revalidate and stale-if-error; supports purge by URL and by
 * surrogate key (cache tag); optionally requires signed URLs for a path prefix.
 */
public final class EdgeCache implements Upstream {

    private record Entry(Response response, Instant storedAt, CacheControl cc) {
    }

    private final String name;
    private final Upstream parent;
    private final Clock clock;
    private final Function<String, String> keyFunction;
    private final UrlSigner signer;
    private final String signedPrefix;
    private final Map<String, Entry> entries = new HashMap<>();
    private long hits, misses, backgroundRevalidations;

    public EdgeCache(String name, Upstream parent, Clock clock) {
        this(name, parent, clock, CacheKey::of, null, null);
    }

    public EdgeCache(String name, Upstream parent, Clock clock, Function<String, String> keyFunction, UrlSigner signer, String signedPrefix) {
        this.name = name;
        this.parent = parent;
        this.clock = clock;
        this.keyFunction = keyFunction;
        this.signer = signer;
        this.signedPrefix = signedPrefix;
    }

    @Override
    public Response fetch(String url) {
        return get(url);
    }

    public Response get(String url) {
        if (signer != null && java.net.URI.create(url).getRawPath().startsWith(signedPrefix) && !signer.verify(url, clock.instant())) {
            return Response.error(403, "invalid or expired signature"); // rejected at the edge, origin never sees it
        }
        String key = keyFunction.apply(url);
        Entry e = entries.get(key);
        Instant now = clock.instant();
        long age = e == null ? 0 : Duration.between(e.storedAt(), now).toSeconds();
        if (e != null && age < e.cc().sharedTtlSeconds()) {
            hits++;
            return e.response().withCacheStatus("HIT");
        }
        if (e != null && age < e.cc().sharedTtlSeconds() + e.cc().staleWhileRevalidate()) {
            hits++;
            backgroundRevalidations++;
            // shortcut: revalidates inline after choosing the stale answer; a real edge does this asynchronously, once per key.
            Response fresh = parent.fetch(url);
            if (fresh.status() < 500) {
                store(key, fresh, now);
            }
            return e.response().withCacheStatus("STALE (revalidating)");
        }
        misses++;
        Response r = parent.fetch(url);
        if (r.status() >= 500) {
            if (e != null && age < e.cc().sharedTtlSeconds() + e.cc().staleIfError()) {
                return e.response().withCacheStatus("STALE (origin error " + r.status() + ")");
            }
            return Response.error(502, name + ": upstream failed with " + r.status());
        }
        store(key, r, now);
        return r.withCacheStatus(CacheControl.parse(r.cacheControl()).cacheable() ? "MISS" : "BYPASS");
    }

    private void store(String key, Response r, Instant now) {
        CacheControl cc = CacheControl.parse(r.cacheControl());
        if (cc.cacheable() && r.status() == 200) {
            entries.put(key, new Entry(r, now, cc));
        } else {
            entries.remove(key);
        }
    }

    /** Purge one URL. */
    public boolean purge(String url) {
        return entries.remove(keyFunction.apply(url)) != null;
    }

    /** Purge every object tagged with this surrogate key (Fastly Surrogate-Key, Cloudflare Cache-Tag). */
    public int purgeTag(String tag) {
        int before = entries.size();
        entries.values().removeIf(e -> e.response().surrogateKeys().contains(tag));
        return before - entries.size();
    }

    public Set<String> cachedKeys() {
        return entries.keySet();
    }

    public long hits() {
        return hits;
    }

    public long misses() {
        return misses;
    }

    public long backgroundRevalidations() {
        return backgroundRevalidations;
    }
}
