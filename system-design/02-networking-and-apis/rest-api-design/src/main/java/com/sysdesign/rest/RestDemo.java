package com.sysdesign.rest;

import com.sysdesign.rest.api.OrdersApi;
import com.sysdesign.rest.client.ApiClient;
import com.sysdesign.rest.client.ApiClient.Response;
import com.sysdesign.rest.json.Json;
import com.sysdesign.rest.pagination.FeedPagination;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Runs every REST API design scenario against a real local server. */
public class RestDemo {

    public static void main(String[] args) throws Exception {
        try (OrdersApi api = new OrdersApi(); ApiClient client = new ApiClient(api.baseUri())) {
            createAndRead(client);
            errors(client);
            idempotency(client);
            concurrency(client);
            pagination(client);
        }
        offsetVsCursor();
    }

    static void createAndRead(ApiClient client) throws Exception {
        header("1. Create and read a resource");
        Response created = show(client, "POST", "/orders", "{\"customer\":\"alice\",\"item\":\"book\",\"quantity\":2}");
        System.out.println("   Location: " + created.header("Location") + ", ETag: " + created.header("ETag"));
        show(client, "GET", created.header("Location"), null);
        Response notModified = client.call("GET", created.header("Location"), null, "If-None-Match", created.header("ETag"));
        System.out.println("GET with If-None-Match -> " + notModified.status() + " (no body)");
    }

    static void errors(ApiClient client) throws Exception {
        header("2. Errors as RFC 9457 problem details");
        show(client, "POST", "/orders", "{\"customer\":\"\",\"quantity\":500}");
        show(client, "POST", "/orders", "{\"customer\": alice}");
        show(client, "GET", "/orders/999", null);
        Response wrongMethod = show(client, "DELETE", "/orders/1", null);
        System.out.println("   Allow: " + wrongMethod.header("Allow"));
    }

    static void idempotency(ApiClient client) throws Exception {
        header("3. Idempotency keys make POST safe to retry");
        String body = "{\"customer\":\"bob\",\"item\":\"lamp\",\"quantity\":1}";
        Response first = client.call("POST", "/orders", body, "Idempotency-Key", "checkout-7f3a");
        Response retry = client.call("POST", "/orders", body, "Idempotency-Key", "checkout-7f3a");
        System.out.printf("first attempt -> %d %s%n", first.status(), first.header("Location"));
        System.out.printf("retry         -> %d %s, Idempotent-Replayed: %s%n", retry.status(), retry.header("Location"), retry.header("Idempotent-Replayed"));
        Response misuse = client.call("POST", "/orders", body.replace("lamp", "sofa"), "Idempotency-Key", "checkout-7f3a");
        System.out.println("same key, different body -> " + misuse.status() + " " + Json.parseObject(misuse.body()).get("detail"));

        Set<String> locations = new HashSet<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Response>> retries = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                retries.add(pool.submit(() -> client.call("POST", "/orders", "{\"customer\":\"carol\",\"item\":\"desk\",\"quantity\":1}",
                        "Idempotency-Key", "checkout-9c1e")));
            }
            for (Future<Response> f : retries) {
                locations.add(f.get().header("Location"));
            }
        }
        System.out.println("20 concurrent retries with one key -> orders created: " + locations);
    }

    static void concurrency(ApiClient client) throws Exception {
        header("4. Optimistic concurrency with ETag / If-Match");
        Response created = client.call("POST", "/orders", "{\"customer\":\"dave\",\"item\":\"chair\",\"quantity\":1}");
        String location = created.header("Location");
        String etag = created.header("ETag");
        show(client, "PATCH", location, "{\"quantity\":3}");
        Response editorA = client.call("PATCH", location, "{\"quantity\":4}", "If-Match", etag);
        System.out.println("editor A, If-Match " + etag + " -> " + editorA.status() + ", new ETag " + editorA.header("ETag"));
        Response editorB = client.call("PATCH", location, "{\"quantity\":9}", "If-Match", etag);
        System.out.println("editor B, If-Match " + etag + " -> " + editorB.status() + " " + Json.parseObject(editorB.body()).get("detail"));
        client.call("PATCH", location, "{\"status\":\"CANCELLED\"}", "If-Match", editorA.header("ETag"));
        Response afterCancel = client.call("PATCH", location, "{\"quantity\":2}", "If-Match", "\"v3\"");
        System.out.println("change a cancelled order -> " + afterCancel.status() + " " + Json.parseObject(afterCancel.body()).get("detail"));
    }

    static void pagination(ApiClient client) throws Exception {
        header("5. Cursor pagination with next links");
        String next = "/orders?limit=2";
        int page = 1;
        while (next != null) {
            Response r = client.call("GET", next, null);
            var json = Json.parseObject(r.body());
            List<Object> ids = ((List<?>) json.get("items")).stream().map(o -> ((java.util.Map<?, ?>) o).get("id")).map(Object.class::cast).toList();
            System.out.printf("page %d GET %-38s -> ids %s%n", page++, next, ids);
            next = (String) json.get("next");
        }
        show(client, "GET", "/orders?limit=500", null);
    }

    static void offsetVsCursor() {
        header("6. Offset vs cursor while new posts arrive (newest first, 5 per page)");
        FeedPagination feed = new FeedPagination(20);
        FeedPagination.Page offset1 = feed.byOffset(0, 5);
        FeedPagination.Page cursor1 = feed.byCursor(null, 5);
        feed.publish();
        feed.publish();
        System.out.println("page 1 (both): " + offset1.ids() + "  ... then 2 new posts are published");
        System.out.println("page 2 offset: " + feed.byOffset(5, 5).ids() + "  <- 16 and 17 shown again");
        System.out.println("page 2 cursor: " + feed.byCursor(cursor1.ids().getLast(), 5).ids());

        FeedPagination big = new FeedPagination(1_000_000);
        System.out.printf("page 20,000 by offset scans %,d rows; by cursor scans %,d%n",
                big.byOffset(999_950, 50).rowsScanned(), big.byCursor(51, 50).rowsScanned());
    }

    private static Response show(ApiClient client, String method, String path, String body) throws Exception {
        Response r = client.call(method, path, body);
        System.out.printf("%s %s -> %d %s%n", method, path, r.status(), r.body());
        return r;
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
