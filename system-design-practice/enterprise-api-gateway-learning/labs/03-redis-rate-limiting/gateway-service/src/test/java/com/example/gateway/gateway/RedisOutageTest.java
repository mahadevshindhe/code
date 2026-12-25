package com.example.gateway.gateway;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/** F1 and F2: nothing listens on the Redis port. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "spring.data.redis.port=1"})
class RedisOutageTest {

    static final WireMockServer backend = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @Autowired
    MeterRegistry meters;

    @DynamicPropertySource
    static void backendUrl(DynamicPropertyRegistry registry) {
        backend.start();
        backend.stubFor(any(anyUrl()).willReturn(ok()));
        registry.add("BACKEND_URL", backend::baseUrl);
    }

    @AfterAll
    static void stop() {
        backend.stop();
    }

    @Test
    void quotesFailOpenAndExportsFailClosed() {
        WebTestClient client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();

        client.get().uri("/api/v1/quotes").header("X-Client-Id", "basic-1").exchange()
                .expectStatus().isOk();
        client.post().uri("/api/v1/exports").header("X-Client-Id", "basic-1").exchange()
                .expectStatus().isEqualTo(503);

        assertThat(meters.counter("quota.store.errors", "policy", "basic").count()).isEqualTo(1);
        assertThat(meters.counter("quota.store.errors", "policy", "exports").count()).isEqualTo(1);
    }
}
