package com.sysdesign.cdn;

import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Turns a request URL into a cache key. Equivalent URLs must map to one key, or every variation is a
 * separate miss: lowercase the host, sort query parameters, and drop parameters that don't change the
 * response (marketing trackers, URL-signing parameters).
 */
public final class CacheKey {

    private CacheKey() {
    }

    public static String of(String url) {
        URI uri = URI.create(url);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String query = uri.getRawQuery() == null ? "" : Arrays.stream(uri.getRawQuery().split("&"))
                .filter(p -> !p.isEmpty() && !ignored(p.split("=", 2)[0]))
                .sorted()
                .collect(Collectors.joining("&"));
        return host + uri.getRawPath() + (query.isEmpty() ? "" : "?" + query);
    }

    /** Only the path and query as sent, the way a CDN with default settings would key it. */
    public static String raw(String url) {
        URI uri = URI.create(url);
        return uri.getHost() + uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }

    private static boolean ignored(String name) {
        return name.startsWith("utm_") || name.equals("fbclid") || name.equals("gclid")
                || name.equals("expires") || name.equals("sig");
    }
}
