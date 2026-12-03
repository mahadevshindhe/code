package com.example.reactivecommerce.lab;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.test.StepVerifier;

/** Plain unit test of the lab routes: no Spring context, routes bound directly. Real time, small values. */
class LabRouterTest {

    private final WebTestClient client = WebTestClient.bindToRouterFunction(new LabRouter().labRoutes()).build();

    @Test
    void switchMapComparisonInRealTime() {
        client.get().uri("/lab/operators/switch-map").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.strategy").isEqualTo("SWITCH_MAP")
                .jsonPath("$.emissions[*].item").isEqualTo(java.util.List.of("item-2", "item-4"));
    }

    @Test
    void ndjsonStreamsTheRequestedNumberOfRows() {
        var rows = client.get().uri("/lab/stream/ndjson?count=5000").accept(MediaType.APPLICATION_NDJSON).exchange()
                .expectStatus().isOk()
                .returnResult(LabRouter.Tick.class)
                .getResponseBody();
        StepVerifier.create(rows).expectNextCount(5000).verifyComplete();
    }
}
