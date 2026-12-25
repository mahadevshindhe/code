package com.example.gateway.gateway;

import java.util.stream.IntStream;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
class CanaryRoutingTest {

    static final WireMockServer stable = new WireMockServer(options().dynamicPort());
    static final WireMockServer canary = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @LocalManagementPort
    int managementPort;

    WebTestClient client;
    WebTestClient management;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        stable.start();
        canary.start();
        stable.stubFor(get("/prices/sku-1").willReturn(ok().withHeader("X-Served-By", "stable")));
        canary.stubFor(get("/prices/sku-1").willReturn(ok().withHeader("X-Served-By", "canary")));
        registry.add("PRICING_STABLE_URL", stable::baseUrl);
        registry.add("PRICING_CANARY_URL", canary::baseUrl);
    }

    @AfterAll
    static void stop() {
        stable.stop();
        canary.stop();
    }

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        management = WebTestClient.bindToServer().baseUrl("http://localhost:" + managementPort).build();
    }

    @Test
    void weightsCanBeChangedAtRunTime() throws InterruptedException {
        changeWeight(0);
        assertThat(canaryShare(100)).isZero();
        changeWeight(100);
        assertThat(canaryShare(100)).isEqualTo(100);
        changeWeight(30);
        // Expected 150 of 500, standard deviation about 10: the range covers five deviations.
        assertThat(canaryShare(500)).isBetween(99L, 201L);
    }

    @Test
    void headerOverrideIgnoresTheWeight() throws InterruptedException {
        changeWeight(0);
        assertThat(servedBy("always")).isEqualTo("canary");
        changeWeight(100);
        assertThat(servedBy("never")).isEqualTo("stable");
    }

    @Test
    void changingTheWeightRequiresTheReleaseManager() {
        management.post().uri("/actuator/canary").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"weight\":50}").exchange().expectStatus().isUnauthorized();
        management.post().uri("/actuator/canary").headers(headers -> headers.setBasicAuth("release-manager", "wrong"))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"weight\":50}").exchange()
                .expectStatus().isUnauthorized();
        client.get().uri("/actuator/canary").exchange().expectStatus().isNotFound();
    }

    @Test
    void invalidWeightIsRejected() {
        post(101).expectStatus().isBadRequest();
    }

    @Test
    void metricsDistinguishTheVersions() {
        servedBy("always");
        management.get().uri("/actuator/prometheus").exchange().expectStatus().isOk()
                .expectBody(String.class).value(body -> assertThat(body)
                        .contains("spring_cloud_gateway_requests_seconds_bucket")
                        .contains("routeId=\"pricing-canary-forced\""));
    }

    @Test
    void customerHashIsStableAndRoughlyUniform() {
        long below10 = IntStream.range(0, 10_000)
                .filter(i -> CustomerHashRoutePredicateFactory.bucket("c-" + i) < 10).count();
        assertThat(below10).isBetween(800L, 1200L);
    }

    private void changeWeight(int weight) throws InterruptedException {
        post(weight).expectStatus().isOk().expectBody().jsonPath("$.weight").isEqualTo(weight);
        Thread.sleep(300); // the routes are refreshed asynchronously
    }

    private WebTestClient.ResponseSpec post(int weight) {
        return management.post().uri("/actuator/canary")
                .headers(headers -> headers.setBasicAuth("release-manager", "lab-only"))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"weight\":" + weight + "}").exchange();
    }

    private long canaryShare(int requests) {
        return IntStream.range(0, requests).filter(i -> "canary".equals(servedBy(null))).count();
    }

    private String servedBy(String override) {
        return client.get().uri("/api/v1/prices/sku-1")
                .headers(headers -> {
                    if (override != null) {
                        headers.set("X-Canary", override);
                    }
                }).exchange().expectStatus().isOk()
                .returnResult(Void.class).getResponseHeaders().getFirst("X-Served-By");
    }
}
