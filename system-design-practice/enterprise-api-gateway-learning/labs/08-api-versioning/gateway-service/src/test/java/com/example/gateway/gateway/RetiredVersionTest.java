package com.example.gateway.gateway;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/** v1 has been retired, and v2 is stopped. Also covers the switch to the adapter path. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0", "ORDER_V2_URL=http://localhost:1"})
class RetiredVersionTest {

    static final WireMockServer adapter = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        adapter.start();
        registry.add("ORDER_V1_URL", adapter::baseUrl);
        registry.add("ORDER_V1_PATH", () -> "/v1/orders");
        registry.add("V1_RETIRED_AT", () -> retiredAt);
    }

    static String retiredAt = "2020-01-01T00:00:00Z";

    @AfterAll
    static void stop() {
        adapter.stop();
    }

    @Test
    void retiredVersionIs410WithAMigrationLink() {
        client().get().uri("/api/v1/orders/1001").exchange()
                .expectStatus().isEqualTo(410)
                .expectHeader().exists("Link")
                .expectBody().jsonPath("$.migrationUrl").exists();
        adapter.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void stoppedV2Is503() {
        client().get().uri("/api/v2/orders/1001").exchange().expectStatus().isEqualTo(503);
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }
}
