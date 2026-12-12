package com.sysdesign.rest;

import com.sysdesign.rest.api.OrdersApi;
import com.sysdesign.rest.client.ApiClient;
import com.sysdesign.rest.client.ApiClient.Response;
import com.sysdesign.rest.json.Json;
import com.sysdesign.rest.pagination.FeedPagination;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class RestTest {

    private static final String ORDER = "{\"customer\":\"alice\",\"item\":\"book\",\"quantity\":2}";

    private OrdersApi api;
    private ApiClient client;

    @BeforeEach
    void start() throws Exception {
        api = new OrdersApi();
        client = new ApiClient(api.baseUri());
    }

    @AfterEach
    void stop() {
        client.close();
        api.close();
    }

    @Test
    void jsonRoundTrip() {
        Object parsed = Json.parse("{\"a\":[1,2.5,\"x\\\"y\"],\"b\":{\"c\":null,\"d\":true}}");
        assertEquals("{\"a\":[1,2.5,\"x\\\"y\"],\"b\":{\"c\":null,\"d\":true}}", Json.write(parsed));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\": nope}"));
    }

    @Test
    void createReturns201WithLocationAndReadSupports304() throws Exception {
        Response created = client.call("POST", "/orders", ORDER);
        assertEquals(201, created.status());
        assertEquals("/orders/1", created.header("Location"));
        assertEquals("application/json", created.header("Content-Type"));

        Response read = client.call("GET", "/orders/1", null);
        assertEquals("book", Json.parseObject(read.body()).get("item"));
        assertEquals(304, client.call("GET", "/orders/1", null, "If-None-Match", read.header("ETag")).status());
    }

    @Test
    void errorsAreProblemDetails() throws Exception {
        Response invalid = client.call("POST", "/orders", "{\"customer\":\"\",\"quantity\":500}");
        assertEquals(422, invalid.status());
        assertEquals("application/problem+json", invalid.header("Content-Type"));
        Map<String, Object> problem = Json.parseObject(invalid.body());
        assertEquals(3, ((List<?>) problem.get("errors")).size(), "customer, item and quantity");
        assertEquals("https://api.shop.example/problems/validation", problem.get("type"));

        assertEquals(400, client.call("POST", "/orders", "{oops").status());
        assertEquals(404, client.call("GET", "/orders/42", null).status());
        Response wrongMethod = client.call("DELETE", "/orders/1", null);
        assertEquals(405, wrongMethod.status());
        assertEquals("GET, PATCH", wrongMethod.header("Allow"));
    }

    @Test
    void idempotencyKeyReplaysInsteadOfCreatingTwice() throws Exception {
        Response first = client.call("POST", "/orders", ORDER, "Idempotency-Key", "k1");
        Response retry = client.call("POST", "/orders", ORDER, "Idempotency-Key", "k1");
        assertEquals(first.header("Location"), retry.header("Location"));
        assertEquals("true", retry.header("Idempotent-Replayed"));
        assertEquals(422, client.call("POST", "/orders", ORDER.replace("book", "pen"), "Idempotency-Key", "k1").status());
        assertEquals("/orders/2", client.call("POST", "/orders", ORDER).header("Location"), "no key: a new order");
    }

    @Test
    void concurrentRetriesWithOneKeyCreateOneOrder() throws Exception {
        Set<String> locations = new HashSet<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Response>> calls = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                calls.add(pool.submit(() -> client.call("POST", "/orders", ORDER, "Idempotency-Key", "same")));
            }
            for (Future<Response> f : calls) {
                locations.add(f.get().header("Location"));
            }
        }
        assertEquals(Set.of("/orders/1"), locations);
    }

    @Test
    void ifMatchPreventsLostUpdates() throws Exception {
        String etag = client.call("POST", "/orders", ORDER).header("ETag");
        assertEquals(428, client.call("PATCH", "/orders/1", "{\"quantity\":3}").status());

        Response a = client.call("PATCH", "/orders/1", "{\"quantity\":3}", "If-Match", etag);
        assertEquals(200, a.status());
        assertEquals(412, client.call("PATCH", "/orders/1", "{\"quantity\":9}", "If-Match", etag).status());

        Response cancelled = client.call("PATCH", "/orders/1", "{\"status\":\"CANCELLED\"}", "If-Match", a.header("ETag"));
        assertEquals(200, cancelled.status());
        assertEquals(409, client.call("PATCH", "/orders/1", "{\"quantity\":1}", "If-Match", cancelled.header("ETag")).status());
    }

    @Test
    void cursorPaginationVisitsEveryOrderOnce() throws Exception {
        for (int i = 0; i < 5; i++) {
            client.call("POST", "/orders", ORDER);
        }
        List<Object> seen = new ArrayList<>();
        String next = "/orders?limit=2";
        while (next != null) {
            Map<String, Object> page = Json.parseObject(client.call("GET", next, null).body());
            ((List<?>) page.get("items")).forEach(o -> seen.add(((Map<?, ?>) o).get("id")));
            next = (String) page.get("next");
        }
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), seen);
        assertEquals(400, client.call("GET", "/orders?limit=500", null).status());
        assertEquals(400, client.call("GET", "/orders?cursor=garbage", null).status());
    }

    @Test
    void offsetPagingDuplicatesUnderInsertsCursorDoesNot() {
        FeedPagination feed = new FeedPagination(20);
        List<Integer> page1 = feed.byOffset(0, 5).ids();
        feed.publish();
        assertEquals(page1.getLast(), feed.byOffset(5, 5).ids().getFirst(), "offset shows the last item again");
        assertEquals(page1.getLast() - 1, feed.byCursor(page1.getLast(), 5).ids().getFirst());
        assertEquals(1_000, new FeedPagination(1_000).byOffset(990, 10).rowsScanned());
        assertEquals(10, new FeedPagination(1_000).byCursor(11, 10).rowsScanned());
    }
}
