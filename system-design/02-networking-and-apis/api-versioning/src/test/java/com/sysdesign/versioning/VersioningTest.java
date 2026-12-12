package com.sysdesign.versioning;

import com.sysdesign.versioning.api.CustomerApi;
import com.sysdesign.versioning.api.VersionAdapters;
import com.sysdesign.versioning.compat.SchemaDiff;
import com.sysdesign.versioning.compat.SchemaDiff.Direction;
import com.sysdesign.versioning.compat.SchemaDiff.Field;
import com.sysdesign.versioning.compat.SchemaDiff.Severity;
import com.sysdesign.versioning.strategy.VersionResolver;
import com.sysdesign.versioning.strategy.VersionResolver.Strategy;
import com.sysdesign.versioning.tolerant.ClientReaders;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static com.sysdesign.versioning.VersioningDemo.get;
import static org.junit.jupiter.api.Assertions.*;

class VersioningTest {

    private final VersionResolver resolver = new VersionResolver(Set.of(1, 2, 3), Set.of(0), 1);

    @Test
    void resolvesEveryStrategy() {
        assertEquals(new VersionResolver.Resolution(2, Strategy.URI_PATH, "/customers/1"), resolver.resolve("/v2/customers/1", Map.of(), Map.of()));
        assertEquals(Strategy.MEDIA_TYPE, resolver.resolve("/customers/1", Map.of(), Map.of("accept", "application/vnd.shop.v3+json")).strategy());
        assertEquals(3, resolver.resolve("/customers/1", Map.of(), Map.of("api-version", "3")).version());
        assertEquals(2, resolver.resolve("/customers/1", Map.of("version", "2"), Map.of()).version());
        assertEquals(new VersionResolver.Resolution(1, Strategy.DEFAULT, "/customers/1"), resolver.resolve("/customers/1", Map.of(), Map.of()));
    }

    @Test
    void rejectsUnknownAndRetiredVersions() {
        assertEquals(404, assertThrows(VersionResolver.VersionException.class, () -> resolver.resolve("/v9/x", Map.of(), Map.of())).status());
        assertEquals(406, assertThrows(VersionResolver.VersionException.class,
                () -> resolver.resolve("/x", Map.of(), Map.of("accept", "application/vnd.shop.v9+json"))).status());
        assertEquals(400, assertThrows(VersionResolver.VersionException.class,
                () -> resolver.resolve("/x", Map.of(), Map.of("api-version", "latest"))).status());
        assertEquals(410, assertThrows(VersionResolver.VersionException.class, () -> resolver.resolve("/v0/x", Map.of(), Map.of())).status());
    }

    @Test
    void adaptersDowngradeTheLatestModel() {
        Map<String, Object> address = new LinkedHashMap<>(Map.of("city", "London", "country", "GB"));
        Map<String, Object> v3 = new LinkedHashMap<>();
        v3.put("id", 1L);
        v3.put("firstName", "Ada");
        v3.put("lastName", "Lovelace");
        v3.put("address", address);
        assertEquals(v3, VersionAdapters.render(v3, 3));
        assertEquals(Map.of("id", 1L, "firstName", "Ada", "lastName", "Lovelace", "city", "London", "country", "GB"), VersionAdapters.render(v3, 2));
        assertEquals(Map.of("id", 1L, "name", "Ada Lovelace", "city", "London", "country", "GB"), VersionAdapters.render(v3, 1));
    }

    @Test
    void serverServesEachVersionWithDeprecationHeaders() throws Exception {
        try (CustomerApi api = new CustomerApi(); HttpClient http = HttpClient.newHttpClient()) {
            HttpResponse<String> v1 = get(http, api.baseUri(), "/v1/customers/1");
            assertTrue(v1.body().contains("\"name\":\"Ada Lovelace\""));
            assertEquals(CustomerApi.V1_SUNSET, v1.headers().firstValue("Sunset").orElseThrow());
            assertEquals(CustomerApi.V1_DEPRECATED, v1.headers().firstValue("Deprecation").orElseThrow());

            HttpResponse<String> v3 = get(http, api.baseUri(), "/customers/1", "Accept", "application/vnd.shop.v3+json");
            assertTrue(v3.body().contains("\"address\":{"));
            assertEquals("application/vnd.shop.v3+json", v3.headers().firstValue("Content-Type").orElseThrow());
            assertTrue(v3.headers().firstValue("Deprecation").isEmpty());
            assertEquals("Accept, API-Version", v3.headers().firstValue("Vary").orElseThrow());

            assertEquals(410, get(http, api.baseUri(), "/v0/customers/1").statusCode());
            assertEquals(404, get(http, api.baseUri(), "/v2/customers/99").statusCode());
        }
    }

    @Test
    void classifiesChangesByDirection() {
        Map<String, Field> before = Map.of("id", Field.of("integer", true), "status", Field.ofEnum(true, "A", "B"));
        Map<String, Field> addField = Map.of("id", Field.of("integer", true), "status", Field.ofEnum(true, "A", "B"), "x", Field.of("string", false));
        assertEquals(Severity.SAFE, SchemaDiff.worst(SchemaDiff.diff(before, addField, Direction.RESPONSE)));

        Map<String, Field> addEnum = Map.of("id", Field.of("integer", true), "status", Field.ofEnum(true, "A", "B", "C"));
        assertEquals(Severity.RISKY, SchemaDiff.worst(SchemaDiff.diff(before, addEnum, Direction.RESPONSE)));
        assertEquals(Severity.SAFE, SchemaDiff.worst(SchemaDiff.diff(before, addEnum, Direction.REQUEST)));

        Map<String, Field> retyped = Map.of("id", Field.of("string", true), "status", Field.ofEnum(true, "A", "B"));
        assertEquals(Severity.BREAKING, SchemaDiff.worst(SchemaDiff.diff(before, retyped, Direction.RESPONSE)));

        Map<String, Field> requiredAdded = Map.of("id", Field.of("integer", true), "status", Field.ofEnum(true, "A", "B"), "x", Field.of("string", true));
        assertEquals(Severity.BREAKING, SchemaDiff.worst(SchemaDiff.diff(before, requiredAdded, Direction.REQUEST)));

        Map<String, Field> optionalNow = Map.of("id", Field.of("integer", false), "status", Field.ofEnum(true, "A", "B"));
        assertEquals(Severity.BREAKING, SchemaDiff.worst(SchemaDiff.diff(before, optionalNow, Direction.RESPONSE)));
        assertEquals(Severity.SAFE, SchemaDiff.worst(SchemaDiff.diff(before, optionalNow, Direction.REQUEST)));
    }

    @Test
    void tolerantReaderSurvivesAdditiveChanges() {
        Map<String, Object> body = Map.of("id", 1L, "name", "Ada", "tier", "PLATINUM", "extra", true);
        assertThrows(ClientReaders.UnknownFieldException.class, () -> ClientReaders.strict(body));
        assertEquals(new ClientReaders.Customer(1, "Ada", "STANDARD"), ClientReaders.tolerant(body));
        assertEquals(new ClientReaders.Customer(1, "Ada", "STANDARD"), ClientReaders.strict(Map.of("id", 1L, "name", "Ada")));
    }
}
