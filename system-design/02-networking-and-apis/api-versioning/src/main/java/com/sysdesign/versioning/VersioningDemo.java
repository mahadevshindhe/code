package com.sysdesign.versioning;

import com.sysdesign.versioning.api.CustomerApi;
import com.sysdesign.versioning.api.VersionAdapters;
import com.sysdesign.versioning.compat.SchemaDiff;
import com.sysdesign.versioning.compat.SchemaDiff.Direction;
import com.sysdesign.versioning.compat.SchemaDiff.Field;
import com.sysdesign.versioning.tolerant.ClientReaders;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

/** Runs every API versioning scenario in order. */
public class VersioningDemo {

    public static void main(String[] args) throws Exception {
        try (CustomerApi api = new CustomerApi(); HttpClient http = HttpClient.newHttpClient()) {
            strategies(http, api.baseUri());
            deprecation(http, api.baseUri());
            errors(http, api.baseUri());
        }
        adapters();
        compatibility();
        tolerantReader();
    }

    static void strategies(HttpClient http, URI base) throws Exception {
        header("1. Four places to put the version (one server, one internal model)");
        show(http, base, "URI path", "/v1/customers/1");
        show(http, base, "URI path", "/v2/customers/1");
        show(http, base, "media type", "/customers/1", "Accept", "application/vnd.shop.v3+json");
        show(http, base, "custom header", "/customers/1", "API-Version", "2");
        show(http, base, "query param", "/customers/1?version=3");
        show(http, base, "no version (pinned default)", "/customers/1");
    }

    static void deprecation(HttpClient http, URI base) throws Exception {
        header("2. Telling clients v1 is going away (RFC 9745 Deprecation, RFC 8594 Sunset)");
        HttpResponse<String> r = get(http, base, "/v1/customers/1");
        for (String h : new String[]{"Deprecation", "Sunset", "Link", "Vary"}) {
            System.out.printf("%-12s %s%n", h + ":", r.headers().firstValue(h).orElse("-"));
        }
        System.out.println("v3 response has Deprecation? " + get(http, base, "/v3/customers/1").headers().firstValue("Deprecation").isPresent());
    }

    static void errors(HttpClient http, URI base) throws Exception {
        header("3. Unknown and retired versions");
        show(http, base, "unknown path version", "/v9/customers/1");
        show(http, base, "unknown media type", "/customers/1", "Accept", "application/vnd.shop.v9+json");
        show(http, base, "garbage header", "/customers/1", "API-Version", "latest");
        show(http, base, "retired beta", "/v0/customers/1");
    }

    static void adapters() {
        header("4. Version adapters: build v3, downgrade on the way out");
        VersionAdapters.changelog().forEach(c -> System.out.println("  " + c));
        System.out.println("Adding v4 = one new adapter; v1-v3 clients are untouched and tested by the same chain.");
    }

    static void compatibility() {
        header("5. Is this change breaking? (response vs request)");
        Map<String, Field> v1 = Map.of("id", Field.of("integer", true), "name", Field.of("string", true),
                "status", Field.ofEnum(true, "ACTIVE", "CLOSED"));
        Map<String, Field> v1Point1 = Map.of("id", Field.of("integer", true), "name", Field.of("string", true),
                "status", Field.ofEnum(true, "ACTIVE", "CLOSED", "SUSPENDED"), "tier", Field.of("string", false));
        Map<String, Field> v2 = Map.of("id", Field.of("string", true), "firstName", Field.of("string", true),
                "lastName", Field.of("string", true), "status", Field.ofEnum(true, "ACTIVE", "CLOSED"));
        print("response v1 -> v1.1 (add field, add enum value)", SchemaDiff.diff(v1, v1Point1, Direction.RESPONSE));
        print("response v1 -> v2 (split name, id becomes string)", SchemaDiff.diff(v1, v2, Direction.RESPONSE));

        Map<String, Field> createV1 = Map.of("name", Field.of("string", true), "email", Field.of("string", false));
        Map<String, Field> createNext = Map.of("name", Field.of("string", true), "email", Field.of("string", true),
                "marketingOptIn", Field.of("boolean", false));
        print("request: email becomes required, optional field added", SchemaDiff.diff(createV1, createNext, Direction.REQUEST));
    }

    static void print(String title, java.util.List<SchemaDiff.Change> changes) {
        System.out.println(title + " -> overall " + SchemaDiff.worst(changes));
        changes.forEach(c -> System.out.println("    " + c));
    }

    static void tolerantReader() {
        header("6. Tolerant reader: server adds fields and a new enum value without a new version");
        Map<String, Object> body = Map.of("id", 1L, "name", "Ada", "tier", "PLATINUM", "loyaltyPoints", 1200L);
        try {
            ClientReaders.strict(body);
        } catch (ClientReaders.UnknownFieldException e) {
            System.out.println("strict client   -> crashes: " + e.getMessage());
        }
        System.out.println("tolerant client -> " + ClientReaders.tolerant(body) + " (unknown tier mapped to a safe default)");
    }

    private static void show(HttpClient http, URI base, String label, String path, String... headers) throws Exception {
        HttpResponse<String> r = get(http, base, path, headers);
        String headerText = headers.length == 0 ? "" : " [" + headers[0] + ": " + headers[1] + "]";
        System.out.printf("%-28s GET %s%s%n    -> %d %s  (Content-Type %s)%n", label, path, headerText, r.statusCode(), r.body(),
                r.headers().firstValue("Content-Type").orElse("-"));
    }

    static HttpResponse<String> get(HttpClient http, URI base, String path, String... headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(base.resolve(path));
        for (int i = 0; i < headers.length; i += 2) {
            b.header(headers[i], headers[i + 1]);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
