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

/** Exercise 5: all ways to reach v1 lead to the adapter path in order-service-v2. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0", "ORDER_V1_PATH=/v1/orders", "V1_RETIRED_AT=2099-12-31T23:59:59Z"})
class AdapterRoutingTest {

    static final WireMockServer adapter = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        adapter.start();
        adapter.stubFor(get("/v1/orders/1001").willReturn(okJson("{}")));
        registry.add("ORDER_V1_URL", adapter::baseUrl);
    }

    @AfterAll
    static void stop() {
        adapter.stop();
    }

    @Test
    void v1RequestsReachTheAdapter() {
        WebTestClient client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        client.get().uri("/api/v1/orders/1001").exchange().expectStatus().isOk();
        client.get().uri("/api/orders/1001").exchange().expectStatus().isOk();
        client.get().uri("/api/orders/1001").header("X-API-Version", "1").exchange().expectStatus().isOk();
    }
}
