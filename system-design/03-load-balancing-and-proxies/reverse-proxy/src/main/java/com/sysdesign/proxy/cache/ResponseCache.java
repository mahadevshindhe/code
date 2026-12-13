package com.sysdesign.proxy.cache;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Callable;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A proxy micro-cache (like NGINX proxy_cache or Varnish) that honours the upstream's Cache-Control.
 * Concurrent misses for the same key are coalesced into one upstream call, so a cache expiry on a
 * hot key does not become a stampede on the backend.
 */
public final class ResponseCache {

    public record Entry(int status, String contentType, String cacheControl, byte[] body, long expiresAtNanos) {
    }

    public record Lookup(Entry entry, boolean hit) {
    }

    private static final Pattern MAX_AGE = Pattern.compile("max-age=(\\d+)");

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<Entry>> inFlight = new ConcurrentHashMap<>();
    private final LongSupplier nanoClock;

    public ResponseCache(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    /** Returns a fresh cached entry, or runs {@code fetch} once for all concurrent callers of this key. */
    public Lookup get(String key, Callable<Entry> fetch) throws Exception {
        Entry cached = entries.get(key);
        if (cached != null && nanoClock.getAsLong() < cached.expiresAtNanos()) {
            return new Lookup(cached, true);
        }
        CompletableFuture<Entry> mine = new CompletableFuture<>();
        CompletableFuture<Entry> leader = inFlight.putIfAbsent(key, mine);
        if (leader != null) {
            try {
                return new Lookup(leader.get(), true); // waited for someone else's fetch: no upstream call
            } catch (ExecutionException e) {
                throw (Exception) e.getCause();
            }
        }
        try {
            Entry fetched = fetch.call();
            if (cacheable(fetched)) {
                entries.put(key, fetched);
            }
            mine.complete(fetched);
            return new Lookup(fetched, false);
        } catch (Exception e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(key);
        }
    }

    /** Expiry time for a response, or 0 if it must not be stored. */
    public long expiresAt(String cacheControl) {
        if (cacheControl == null || cacheControl.contains("no-store") || cacheControl.contains("private")) {
            return 0;
        }
        Matcher m = MAX_AGE.matcher(cacheControl);
        return m.find() ? nanoClock.getAsLong() + Long.parseLong(m.group(1)) * 1_000_000_000L : 0;
    }

    private static boolean cacheable(Entry e) {
        return e.status() == 200 && e.expiresAtNanos() != 0;
    }
}
