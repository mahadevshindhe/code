package com.sysdesign.rest.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sysdesign.rest.json.Json;
import com.sysdesign.rest.orders.OrderStore;
import com.sysdesign.rest.orders.OrderStore.Order;
import com.sysdesign.rest.orders.OrderStore.Status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A small but complete REST resource on the JDK HttpServer:
 * <pre>
 * POST  /orders           create (201 + Location), optional Idempotency-Key
 * GET   /orders?limit&cursor&status   cursor-paginated collection
 * GET   /orders/{id}      read with ETag; If-None-Match gives 304
 * PATCH /orders/{id}      partial update; If-Match required (428), stale version gives 412
 * </pre>
 * Errors are RFC 9457 problem details. In Spring this is a {@code @RestController} plus
 * {@code ProblemDetail} and a {@code @ControllerAdvice}.
 */
public final class OrdersApi implements AutoCloseable {

    private static final Pattern ORDER_PATH = Pattern.compile("/orders/(\\d+)");
    private static final int MAX_PAGE_SIZE = 100;

    private record Reply(int status, Object body, Map<String, String> headers) {
    }

    private record StoredReply(String requestBody, Reply reply) {
    }

    private final HttpServer server;
    private final OrderStore store = new OrderStore();
    // shortcut: idempotency keys live in memory forever; real systems store them in the DB with the order and expire them (e.g. 24 h).
    private final Map<String, StoredReply> idempotency = new ConcurrentHashMap<>();

    public OrdersApi() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    public URI baseUri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        Reply reply;
        try {
            reply = route(exchange, path);
        } catch (Problem p) {
            reply = new Reply(p.status(), p.toJson(path), Map.of());
        } catch (RuntimeException e) {
            // Never leak stack traces or internal messages to clients.
            reply = new Reply(500, new Problem(500, "internal", "Internal Server Error", "Unexpected error").toJson(path), Map.of());
        }
        send(exchange, reply);
    }

    private Reply route(HttpExchange exchange, String path) throws IOException {
        String method = exchange.getRequestMethod();
        if (path.equals("/orders")) {
            return switch (method) {
                case "GET" -> list(exchange);
                case "POST" -> create(exchange);
                default -> methodNotAllowed("GET, POST", path);
            };
        }
        Matcher m = ORDER_PATH.matcher(path);
        if (m.matches()) {
            long id = Long.parseLong(m.group(1));
            return switch (method) {
                case "GET" -> get(exchange, id);
                case "PATCH" -> patch(exchange, id);
                default -> methodNotAllowed("GET, PATCH", path);
            };
        }
        throw new Problem(404, "not-found", "Not Found", "No resource at " + path);
    }

    private Reply create(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
        if (key == null) {
            return createOrder(body);
        }
        AtomicBoolean createdNow = new AtomicBoolean();
        // computeIfAbsent runs once per key, so concurrent retries with the same key create one order.
        StoredReply stored = idempotency.computeIfAbsent(key, k -> {
            createdNow.set(true);
            return new StoredReply(body, createOrder(body));
        });
        if (!stored.requestBody().equals(body)) {
            throw new Problem(422, "idempotency-key-reuse", "Idempotency key reused",
                    "Idempotency-Key " + key + " was already used with a different request body");
        }
        if (createdNow.get()) {
            return stored.reply();
        }
        Map<String, String> headers = new HashMap<>(stored.reply().headers());
        headers.put("Idempotent-Replayed", "true");
        return new Reply(stored.reply().status(), stored.reply().body(), headers);
    }

    private Reply createOrder(String body) {
        Map<String, Object> json = parseBody(body);
        List<Map<String, Object>> errors = new ArrayList<>();
        String customer = requiredText(json, "customer", errors);
        String item = requiredText(json, "item", errors);
        Object quantity = json.get("quantity");
        if (!(quantity instanceof Long q) || q < 1 || q > 100) {
            errors.add(Problem.fieldError("quantity", "must be an integer between 1 and 100"));
        }
        if (!errors.isEmpty()) {
            throw new Problem(422, "validation", "Validation failed", errors.size() + " field(s) are invalid", errors);
        }
        Order order = store.create(customer, item, ((Long) quantity).intValue());
        return new Reply(201, order.toJson(), Map.of("Location", "/orders/" + order.id(), "ETag", order.etag()));
    }

    private Reply get(HttpExchange exchange, long id) {
        Order order = store.find(id).orElseThrow(() -> notFound(id));
        if (order.etag().equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
            return new Reply(304, null, Map.of("ETag", order.etag()));
        }
        return new Reply(200, order.toJson(), Map.of("ETag", order.etag()));
    }

    private Reply patch(HttpExchange exchange, long id) throws IOException {
        Order current = store.find(id).orElseThrow(() -> notFound(id));
        String ifMatch = exchange.getRequestHeaders().getFirst("If-Match");
        if (ifMatch == null) {
            throw new Problem(428, "precondition-required", "Precondition Required",
                    "Send If-Match with the ETag you last read, so concurrent edits are not lost");
        }
        int expectedVersion = parseVersion(ifMatch);
        Map<String, Object> changes = parseBody(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

        if (current.status() != Status.PLACED) {
            throw new Problem(409, "order-not-modifiable", "Conflict",
                    "Order " + id + " is " + current.status() + " and can no longer be changed");
        }
        Status newStatus = current.status();
        if (changes.get("status") instanceof String s) {
            try {
                newStatus = Status.valueOf(s);
            } catch (IllegalArgumentException e) {
                throw new Problem(422, "validation", "Validation failed", "status must be one of PLACED, SHIPPED, CANCELLED",
                        List.of(Problem.fieldError("status", "unknown value " + s)));
            }
        }
        int newQuantity = current.quantity();
        if (changes.containsKey("quantity")) {
            if (!(changes.get("quantity") instanceof Long q) || q < 1 || q > 100) {
                throw new Problem(422, "validation", "Validation failed", "quantity must be between 1 and 100",
                        List.of(Problem.fieldError("quantity", "must be an integer between 1 and 100")));
            }
            newQuantity = q.intValue();
        }
        Status status = newStatus;
        int quantity = newQuantity;
        try {
            Order updated = store.update(id, expectedVersion,
                    o -> new Order(o.id(), o.customer(), o.item(), quantity, status, o.version()));
            return new Reply(200, updated.toJson(), Map.of("ETag", updated.etag()));
        } catch (OrderStore.VersionConflictException e) {
            throw new Problem(412, "stale-version", "Precondition Failed", e.getMessage() + "; re-read the order and retry");
        }
    }

    private Reply list(HttpExchange exchange) {
        Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
        int limit = parseInt(query.getOrDefault("limit", "20"), "limit");
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new Problem(400, "bad-parameter", "Bad Request", "limit must be between 1 and " + MAX_PAGE_SIZE);
        }
        long afterId = query.containsKey("cursor") ? decodeCursor(query.get("cursor")) : 0;
        Status status = null;
        if (query.containsKey("status")) {
            try {
                status = Status.valueOf(query.get("status"));
            } catch (IllegalArgumentException e) {
                throw new Problem(400, "bad-parameter", "Bad Request", "unknown status " + query.get("status"));
            }
        }
        List<Order> page = store.page(afterId, limit + 1, status); // one extra tells us whether there is a next page
        boolean hasMore = page.size() > limit;
        List<Order> items = hasMore ? page.subList(0, limit) : page;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", items.stream().map(Order::toJson).toList());
        String next = null;
        if (hasMore) {
            next = "/orders?limit=" + limit + "&cursor=" + encodeCursor(items.getLast().id())
                    + (status == null ? "" : "&status=" + status);
        }
        body.put("next", next);
        return new Reply(200, body, Map.of());
    }

    /** Opaque cursor: clients must not build or parse it, which leaves us free to change it. */
    static String encodeCursor(long afterId) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(("after:" + afterId).getBytes(StandardCharsets.UTF_8));
    }

    static long decodeCursor(String cursor) {
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            if (!decoded.startsWith("after:")) {
                throw new IllegalArgumentException();
            }
            return Long.parseLong(decoded.substring("after:".length()));
        } catch (IllegalArgumentException e) {
            throw new Problem(400, "bad-parameter", "Bad Request", "cursor is invalid");
        }
    }

    private static Reply methodNotAllowed(String allow, String path) {
        Problem p = new Problem(405, "method-not-allowed", "Method Not Allowed", "Allowed: " + allow);
        return new Reply(405, p.toJson(path), Map.of("Allow", allow));
    }

    private static Problem notFound(long id) {
        return new Problem(404, "not-found", "Not Found", "Order " + id + " does not exist");
    }

    private static Map<String, Object> parseBody(String body) {
        try {
            return Json.parseObject(body);
        } catch (IllegalArgumentException e) {
            throw new Problem(400, "malformed-json", "Bad Request", "Request body is not a valid JSON object: " + e.getMessage());
        }
    }

    private static String requiredText(Map<String, Object> json, String field, List<Map<String, Object>> errors) {
        if (json.get(field) instanceof String s && !s.isBlank()) {
            return s;
        }
        errors.add(Problem.fieldError(field, "is required"));
        return null;
    }

    private static int parseVersion(String etag) {
        try {
            return Integer.parseInt(etag.replace("\"", "").substring(1));
        } catch (RuntimeException e) {
            throw new Problem(400, "bad-etag", "Bad Request", "If-Match is not an ETag issued by this API");
        }
    }

    private static int parseInt(String value, String name) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new Problem(400, "bad-parameter", "Bad Request", name + " must be a number");
        }
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> params = new HashMap<>();
        if (raw == null) {
            return params;
        }
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                params.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return params;
    }

    private static void send(HttpExchange exchange, Reply reply) throws IOException {
        reply.headers().forEach((k, v) -> exchange.getResponseHeaders().set(k, v));
        if (reply.body() == null) {
            exchange.sendResponseHeaders(reply.status(), -1);
            exchange.close();
            return;
        }
        byte[] bytes = Json.write(reply.body()).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", reply.status() >= 400 ? "application/problem+json" : "application/json");
        exchange.sendResponseHeaders(reply.status(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
