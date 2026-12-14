package com.sysdesign.cdn;

import java.util.Locale;

/**
 * The parts of a Cache-Control response header a shared cache (CDN) acts on. s-maxage overrides
 * max-age for shared caches, so a page can be cached 1 hour at the edge but only 60 s in browsers.
 */
public record CacheControl(long sharedTtlSeconds, long staleWhileRevalidate, long staleIfError, boolean cacheable) {

    public static CacheControl parse(String header) {
        long maxAge = -1, sMaxAge = -1, swr = 0, sie = 0;
        boolean cacheable = header != null;
        if (header != null) {
            for (String part : header.toLowerCase(Locale.ROOT).split(",")) {
                String[] kv = part.trim().split("=", 2);
                switch (kv[0]) {
                    case "max-age" -> maxAge = number(kv);
                    case "s-maxage" -> sMaxAge = number(kv);
                    case "stale-while-revalidate" -> swr = number(kv);
                    case "stale-if-error" -> sie = number(kv);
                    case "private", "no-store", "no-cache" -> cacheable = false; // shortcut: no-cache means "revalidate every time"; treated as not cacheable here
                    default -> { }
                }
            }
        }
        long ttl = sMaxAge >= 0 ? sMaxAge : maxAge;
        return new CacheControl(Math.max(ttl, 0), swr, sie, cacheable && ttl > 0);
    }

    private static long number(String[] kv) {
        try {
            return kv.length == 2 ? Long.parseLong(kv[1].trim()) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
