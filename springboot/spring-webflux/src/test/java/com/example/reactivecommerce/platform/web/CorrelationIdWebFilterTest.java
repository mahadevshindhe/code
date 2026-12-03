package com.example.reactivecommerce.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

import reactor.core.publisher.Hooks;
import reactor.core.scheduler.Schedulers;

class CorrelationIdWebFilterTest {

    // Echoes the ID from the Reactor Context and from the MDC after a thread hop
    private final WebTestClient client = WebTestClient
            .bindToRouterFunction(RouterFunctions.route()
                    .GET("/echo", _ -> CorrelationId.current()
                            .publishOn(Schedulers.boundedElastic())
                            .<String>handle((fromContext, sink) -> sink.next(fromContext + "|" + MDC.get(CorrelationId.CONTEXT_KEY)))
                            .flatMap(body -> ServerResponse.ok().bodyValue(body)))
                    .build())
            .webFilter(new CorrelationIdWebFilter())
            .build();

    @BeforeAll
    static void enableContextPropagation() {
        Hooks.enableAutomaticContextPropagation(); // what spring.reactor.context-propagation=auto does in the app
    }

    @AfterAll
    static void disableContextPropagation() {
        Hooks.disableAutomaticContextPropagation();
    }

    @Test
    void propagatesClientSuppliedIdToResponseContextAndMdcAcrossThreads() {
        client.get().uri("/echo").header(CorrelationId.HEADER, "order-flow-42")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(CorrelationId.HEADER, "order-flow-42")
                .expectBody(String.class).isEqualTo("order-flow-42|order-flow-42");
    }

    @Test
    void generatesIdWhenHeaderMissing() {
        String header = client.get().uri("/echo").exchange()
                .expectStatus().isOk()
                .returnResult(String.class).getResponseHeaders().getFirst(CorrelationId.HEADER);
        assertThat(header).matches("[0-9a-f-]{36}");
    }

    @Test
    void replacesUnsafeIdToPreventLogAndHeaderInjection() {
        String header = client.get().uri("/echo").header(CorrelationId.HEADER, "abc\" injected=1 <script>")
                .exchange()
                .returnResult(String.class).getResponseHeaders().getFirst(CorrelationId.HEADER);
        assertThat(header).doesNotContain("script").matches("[0-9a-f-]{36}");
    }

    @Test
    void noIdOutsideRequest() {
        assertThat(CorrelationId.current().blockOptional()).isEmpty();
    }

    @Test
    void sanitizeRejectsOverlongValues() {
        assertThat(CorrelationId.sanitizeOrGenerate("a".repeat(65))).hasSize(36);
        assertThat(CorrelationId.sanitizeOrGenerate("a".repeat(64))).hasSize(64);
    }
}
