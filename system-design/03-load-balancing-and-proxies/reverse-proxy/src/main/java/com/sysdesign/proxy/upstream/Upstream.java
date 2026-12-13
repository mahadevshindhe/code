package com.sysdesign.proxy.upstream;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A backend service behind the proxy. It reports what it received (path and forwarding headers),
 * so the demo can show what the proxy changed, and it can be slowed down or stopped.
 */
public final class Upstream implements AutoCloseable {

    private final String name;
    private final HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private volatile long delayMillis;
    private volatile int cacheMaxAgeSeconds;

    public Upstream(String name) throws IOException {
        this.name = name;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            var h = exchange.getRequestHeaders();
            String body = "service=" + name
                    + " path=" + exchange.getRequestURI()
                    + " method=" + exchange.getRequestMethod()
                    + " x-forwarded-for=" + h.getFirst("X-Forwarded-For")
                    + " x-forwarded-host=" + h.getFirst("X-Forwarded-Host")
                    + " x-request-id=" + h.getFirst("X-Request-Id")
                    + " keep-alive-header=" + h.getFirst("Keep-Alive");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Server", "Jetty(9.4.1) on host ip-10-0-3-17"); // internals a proxy should hide
            if (cacheMaxAgeSeconds > 0) {
                exchange.getResponseHeaders().set("Cache-Control", "public, max-age=" + cacheMaxAgeSeconds);
            }
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    public URI uri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    public String name() {
        return name;
    }

    public int hits() {
        return hits.get();
    }

    public void setDelayMillis(long delayMillis) {
        this.delayMillis = delayMillis;
    }

    public void setCacheMaxAgeSeconds(int seconds) {
        this.cacheMaxAgeSeconds = seconds;
    }

    /** Simulates a crashed instance: connections are refused from now on. */
    @Override
    public void close() {
        server.stop(0);
    }
}
