package com.sysdesign.versioning.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sysdesign.versioning.strategy.VersionResolver;
import com.sysdesign.versioning.strategy.VersionResolver.Resolution;
import com.sysdesign.versioning.strategy.VersionResolver.Strategy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * GET /customers/{id} in versions 1-3 on a real server. v1 is deprecated (it carries Deprecation,
 * Sunset and successor Link headers), v0 was retired (410 Gone).
 */
public final class CustomerApi implements AutoCloseable {

    /** RFC 9745 Deprecation (a structured-field date) and RFC 8594 Sunset (an HTTP date). */
    public static final String V1_DEPRECATED = "@1767225600";      // 2026-01-01
    public static final String V1_SUNSET = "Wed, 30 Jun 2027 00:00:00 GMT";

    private static final Pattern CUSTOMER = Pattern.compile("/customers/(\\d+)");

    private final HttpServer server;
    private final VersionResolver resolver = new VersionResolver(Set.of(1, 2, 3), Set.of(0), 1);
    private final Map<Long, Map<String, Object>> customers = new HashMap<>();

    public CustomerApi() throws IOException {
        customers.put(1L, customer(1, "Ada", "Lovelace", "ada@example.com", "London", "GB"));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    public URI baseUri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void handle(HttpExchange exchange) throws IOException {
        Map<String, String> headers = new HashMap<>();
        exchange.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(), v.getFirst()));
        // Caches must key on whatever carries the version, or v1 clients get cached v3 bodies.
        exchange.getResponseHeaders().set("Vary", "Accept, API-Version");
        Resolution r;
        try {
            r = resolver.resolve(exchange.getRequestURI().getPath(), query(exchange.getRequestURI().getRawQuery()), headers);
        } catch (VersionResolver.VersionException e) {
            send(exchange, e.status(), "application/problem+json", problem(e.status(), e.getMessage()));
            return;
        }
        Matcher m = CUSTOMER.matcher(r.path());
        Map<String, Object> latest = m.matches() ? customers.get(Long.parseLong(m.group(1))) : null;
        if (latest == null) {
            send(exchange, 404, "application/problem+json", problem(404, "no such customer"));
            return;
        }
        exchange.getResponseHeaders().set("API-Version", String.valueOf(r.version()));
        if (r.version() == 1) {
            exchange.getResponseHeaders().set("Deprecation", V1_DEPRECATED);
            exchange.getResponseHeaders().set("Sunset", V1_SUNSET);
            exchange.getResponseHeaders().set("Link", "</v" + VersionAdapters.LATEST + r.path() + ">; rel=\"successor-version\"");
        }
        String type = r.strategy() == Strategy.MEDIA_TYPE ? "application/vnd.shop.v" + r.version() + "+json" : "application/json";
        send(exchange, 200, type, VersionAdapters.render(latest, r.version()));
    }

    private static Map<String, Object> customer(long id, String first, String last, String email, String city, String country) {
        Map<String, Object> address = new LinkedHashMap<>();
        address.put("city", city);
        address.put("country", country);
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("id", id);
        c.put("firstName", first);
        c.put("lastName", last);
        c.put("email", email);
        c.put("address", address);
        return c;
    }

    private static Map<String, Object> problem(int status, String detail) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("status", status);
        p.put("detail", detail);
        return p;
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> params = new HashMap<>();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                String[] kv = pair.split("=", 2);
                if (kv.length == 2) {
                    params.put(kv[0], kv[1]);
                }
            }
        }
        return params;
    }

    private static void send(HttpExchange exchange, int status, String contentType, Map<String, Object> body) throws IOException {
        byte[] bytes = json(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    /** shortcut: tiny JSON writer for maps of strings and numbers; use Jackson in real code. */
    static String json(Object value) {
        return switch (value) {
            case Map<?, ?> m -> m.entrySet().stream()
                    .map(e -> json(String.valueOf(e.getKey())) + ":" + json(e.getValue()))
                    .collect(Collectors.joining(",", "{", "}"));
            case String s -> '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
            default -> String.valueOf(value);
        };
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
