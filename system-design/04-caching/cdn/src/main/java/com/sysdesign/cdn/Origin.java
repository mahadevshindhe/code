package com.sysdesign.cdn;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/** The application servers behind the CDN. Counts every request that gets through. */
public final class Origin implements Upstream {

    private record Content(String body, String cacheControl, Set<String> surrogateKeys) {
    }

    private final Map<String, Content> content = new HashMap<>();
    private String defaultCacheControl = "public, max-age=300";
    private final AtomicLong requests = new AtomicLong();
    private volatile boolean down;

    public Origin publish(String path, String body, String cacheControl, String... surrogateKeys) {
        content.put(path, new Content(body, cacheControl, Set.of(surrogateKeys)));
        return this;
    }

    /** Paths not published explicitly are generated with this header (a catalog of many pages). */
    public Origin defaultCacheControl(String header) {
        this.defaultCacheControl = header;
        return this;
    }

    @Override
    public Response fetch(String url) {
        requests.incrementAndGet();
        if (down) {
            return Response.error(503, "origin unavailable");
        }
        String path = URI.create(url).getRawPath();
        Content c = content.get(path);
        if (c == null) {
            return new Response(200, "generated " + path, defaultCacheControl, Set.of(), "ORIGIN");
        }
        return new Response(200, c.body(), c.cacheControl(), c.surrogateKeys(), "ORIGIN");
    }

    public void setDown(boolean down) {
        this.down = down;
    }

    public long requests() {
        return requests.get();
    }
}
