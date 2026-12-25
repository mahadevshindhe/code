package com.example.gateway.gateway;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/** F3: without Redis the gateway keeps serving, and no probe asks for a restart. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0", "spring.data.redis.port=1", "HOSTNAME=gateway-test"})
class RedisOutageTest {

    static final WireMockServer backend = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @LocalManagementPort
    int managementPort;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        backend.start();
        backend.stubFor(get("/quotes").willReturn(okJson("{}")));
        registry.add("BACKEND_URL", backend::baseUrl);
    }

    @AfterAll
    static void stop() {
        backend.stop();
    }

    @Test
    void trafficAndProbesAreUnaffected() {
        client(port).get().uri("/api/v1/quotes").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Gateway-Instance", "gateway-test");
        client(managementPort).get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
        client(managementPort).get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
    }

    private static WebTestClient client(int port) {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }
}
