package com.example.gateway.gateway;

import java.time.Instant;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "V1_RETIRED_AT=2099-12-31T23:59:59Z"}) // the test must not expire with the real sunset date
class VersionRoutingTest {

    static final WireMockServer v1 = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @Autowired
    MeterRegistry meters;

    static final WireMockServer v2 = new WireMockServer(options().dynamicPort());

    WebTestClient client;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        v1.start();
        v2.start();
        registry.add("ORDER_V1_URL", v1::baseUrl);
        registry.add("ORDER_V2_URL", v2::baseUrl);
    }

    @AfterAll
    static void stop() {
        v1.stop();
        v2.stop();
    }

    @BeforeEach
    void setUp() {
        v1.stubFor(get("/orders/1001").willReturn(okJson("{\"served\":\"v1\"}")));
        v2.stubFor(get("/orders/1001").willReturn(okJson("{\"served\":\"v2\"}")));
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void uriSelectsV1WithDeprecationHeaders() {
        client.get().uri("/api/v1/orders/1001").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Deprecation", "@1798761600")
                .expectHeader().valueEquals("Sunset", "Thu, 31 Dec 2099 23:59:59 GMT")
                .expectHeader().valueEquals("Link", "<https://developer.example.com/migrate-v2>; rel=\"deprecation\"")
                .expectBody().jsonPath("$.served").isEqualTo("v1");
    }

    @Test
    void uriSelectsV2AndWinsOverTheHeader() {
        client.get().uri("/api/v2/orders/1001").header("X-API-Version", "1").exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist("Deprecation")
                .expectBody().jsonPath("$.served").isEqualTo("v2");
    }

    @Test
    void headerSelectsTheVersion() {
        expectByHeader("2", "v2");
        expectByHeader("1", "v1");
    }

    @Test
    void withoutHeaderTheOldestSupportedVersionAnswers() {
        client.get().uri("/api/orders/1001").exchange()
                .expectStatus().isOk()
                .expectHeader().exists("Deprecation")
                .expectBody().jsonPath("$.served").isEqualTo("v1");
    }

    @Test
    void unsupportedVersionListsTheSupportedOnes() {
        client.get().uri("/api/orders/1001").header("X-API-Version", "9").exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.supportedVersions[1]").isEqualTo("2");
    }

    @Test
    void usageIsCountedPerKnownConsumer() {
        client.get().uri("/api/v1/orders/1001").header("X-Client-Id", "partner-a").exchange();
        client.get().uri("/api/v1/orders/1001").header("X-Client-Id", "made-up").exchange();

        assertThat(count("partner-a")).isEqualTo(1);
        assertThat(count("unknown")).isPositive();
        assertThat(meters.find("api.version.requests").tag("consumer", "made-up").counter()).isNull();
    }

    @Test
    void v1IsGoneDuringABrownOutAndAfterRetirement() {
        Instant now = Instant.now();
        assertThat(properties(now.plusSeconds(60), null, null).isV1Gone(now)).isFalse();
        assertThat(properties(now, null, null).isV1Gone(now)).isTrue();
        assertThat(properties(now.plusSeconds(60), now.minusSeconds(1), now.plusSeconds(1)).isV1Gone(now)).isTrue();
        assertThat(properties(now.plusSeconds(60), now.minusSeconds(2), now.minusSeconds(1)).isV1Gone(now)).isFalse();
    }

    private static VersioningProperties properties(Instant retired, Instant from, Instant until) {
        return new VersioningProperties(Instant.EPOCH, retired, from, until, "", java.util.Set.of());
    }

    private void expectByHeader(String version, String served) {
        client.get().uri("/api/orders/1001").header("X-API-Version", version).exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Vary", "X-API-Version")
                .expectBody().jsonPath("$.served").isEqualTo(served);
    }

    private double count(String consumer) {
        return meters.counter("api.version.requests", "version", "v1", "consumer", consumer).count();
    }
}
