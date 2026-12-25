package com.example.gateway.gateway;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/** The same expectations for both stores. Counts are ranges, because buckets refill while a test runs. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        // One client per test, so that tests do not consume each other's quota.
        "lab.quota.clients.burst=basic", "lab.quota.clients.recover=basic", "lab.quota.clients.neighbour=basic",
        "lab.quota.clients.vip=premium", "lab.quota.clients.exporter=basic"})
abstract class AbstractQuotaTest {

    static final WireMockServer backend = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    WebTestClient client;

    @DynamicPropertySource
    static void backendUrl(DynamicPropertyRegistry registry) {
        backend.start();
        backend.stubFor(any(anyUrl()).willReturn(okJson("{}")));
        registry.add("BACKEND_URL", backend::baseUrl);
    }

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void burstIsAcceptedAndTheRestIsRejectedWithRetryAfter() {
        List<Integer> statuses = IntStream.range(0, 30).mapToObj(i -> quote("burst")).toList();

        assertThat(statuses.subList(0, 10)).containsOnly(200);
        assertThat(statuses).contains(429);

        // Drain again, because tokens may have been refilled in the meantime.
        while (quote("burst") != 429) {
            Thread.onSpinWait();
        }
        client.get().uri("/api/v1/quotes").header("X-Client-Id", "burst").exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().valueEquals("Retry-After", "1")
                .expectHeader().valueEquals("X-RateLimit-Burst-Capacity", "10")
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.detail").isEqualTo("Quota for plan basic exceeded.");

        assertThat(quote("neighbour")).as("another client is not affected").isEqualTo(200);
    }

    @Test
    void quotaRecovers() throws InterruptedException {
        while (quote("recover") != 429) {
            Thread.onSpinWait();
        }
        Thread.sleep(Duration.ofMillis(1500));
        assertThat(quote("recover")).isEqualTo(200);
    }

    @Test
    void premiumHasALargerBurst() {
        assertThat(IntStream.range(0, 60).mapToObj(i -> quote("vip"))).containsOnly(200);
    }

    @Test
    void onlyOneExportPerMinute() {
        export().expectStatus().isOk();
        export().expectStatus().isEqualTo(429)
                .expectHeader().value("Retry-After", value -> assertThat(Integer.parseInt(value)).isBetween(50, 60));
    }

    @Test
    void missingOrUnknownIdentityIs401() {
        client.get().uri("/api/v1/quotes").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/v1/profile").exchange().expectStatus().isUnauthorized();
        assertThat(quote("invented")).isEqualTo(401);
    }

    private int quote(String clientId) {
        return client.get().uri("/api/v1/quotes").header("X-Client-Id", clientId).exchange()
                .returnResult(Void.class).getStatus().value();
    }

    private WebTestClient.ResponseSpec export() {
        return client.method(HttpMethod.POST).uri("/api/v1/exports").header("X-Client-Id", "exporter").exchange();
    }
}
