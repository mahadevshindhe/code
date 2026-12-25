package com.example.gateway.gateway;

import java.util.stream.IntStream;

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
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "CANARY_ASSIGNMENT=sticky", "CANARY_WEIGHT=50"})
class StickyAssignmentTest {

    static final WireMockServer pricing = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        pricing.start();
        pricing.stubFor(get("/prices/sku-1").willReturn(ok().withHeader("X-Served-By", "canary")));
        registry.add("PRICING_CANARY_URL", pricing::baseUrl);
        registry.add("PRICING_STABLE_URL", () -> "http://localhost:1"); // answers 503
    }

    @AfterAll
    static void stop() {
        pricing.stop();
    }

    @Test
    void eachCustomerAlwaysGetsTheSameVersion() {
        WebTestClient client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        for (String customer : IntStream.range(0, 20).mapToObj(i -> "c-" + i).toList()) {
            int expected = CustomerHashRoutePredicateFactory.bucket(customer) < 50 ? 200 : 503;
            for (int i = 0; i < 3; i++) {
                int status = client.get().uri("/api/v1/prices/sku-1").header("X-Customer-Id", customer).exchange()
                        .returnResult(Void.class).getStatus().value();
                assertThat(status).as(customer).isEqualTo(expected);
            }
        }
    }
}
