package com.example.reactivecommerce.lab;

import static com.example.reactivecommerce.platform.web.RequestParams.intQueryParam;
import static com.example.reactivecommerce.platform.web.RequestParams.invalid;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;

import com.example.reactivecommerce.lab.OperatorComparison.Strategy;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Live demos of Reactor behaviour over HTTP. Most lab material is executable StepVerifier tests
 * under {@code src/test/java/.../lab}; these routes make a few behaviours visible with curl.
 *
 * <pre>
 * curl localhost:8080/lab/operators/switch-map
 * curl -N localhost:8080/lab/stream/sse?count=5
 * curl -N localhost:8080/lab/stream/ndjson?count=100000 | head
 * </pre>
 */
@Configuration(proxyBeanMethods = false)
public class LabRouter {

    record Tick(long sequence, Instant at) {
    }

    record ComparisonResult(Strategy strategy, List<OperatorComparison.Emission> emissions) {
    }

    @Bean
    RouterFunction<ServerResponse> labRoutes() {
        return RouterFunctions.route()
                .path("/lab", lab -> lab
                        .GET("/operators/{strategy}", LabRouter::compare)
                        .GET("/stream/sse", LabRouter::sse)
                        .GET("/stream/ndjson", LabRouter::ndjson))
                .build();
    }

    private static Mono<ServerResponse> compare(ServerRequest request) {
        Strategy strategy = parseStrategy(request.pathVariable("strategy"));
        return OperatorComparison.run(strategy).collectList()
                .flatMap(emissions -> ServerResponse.ok().bodyValue(new ComparisonResult(strategy, emissions)));
    }

    /** Finite SSE stream; the browser EventSource API consumes it directly. */
    private static Mono<ServerResponse> sse(ServerRequest request) {
        int count = bounded(intQueryParam(request, "count"), 10, 100, "count");
        Flux<ServerSentEvent<Tick>> ticks = Flux.interval(Duration.ofMillis(500))
                .take(count)
                .map(i -> ServerSentEvent.builder(new Tick(i, Instant.now())).id(Long.toString(i)).event("tick").build());
        return ServerResponse.ok().body(BodyInserters.fromServerSentEvents(ticks));
    }

    /**
     * Large NDJSON stream generated on demand. {@code Flux.range} emits only what downstream
     * requests, and Reactor Netty requests more only as the socket drains. A slow client
     * therefore slows production down instead of filling the heap: backpressure end to end.
     */
    private static Mono<ServerResponse> ndjson(ServerRequest request) {
        int count = bounded(intQueryParam(request, "count"), 1_000, 1_000_000, "count");
        Flux<Tick> rows = Flux.range(0, count).map(i -> new Tick(i, Instant.now()));
        return ServerResponse.ok().contentType(MediaType.APPLICATION_NDJSON).body(rows, Tick.class);
    }

    private static Strategy parseStrategy(String value) {
        try {
            return Strategy.valueOf(value.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw invalid("strategy", "must be one of flat-map, flat-map-sequential, concat-map, switch-map");
        }
    }

    private static int bounded(Integer value, int defaultValue, int max, String name) {
        int v = value == null ? defaultValue : value;
        if (v < 1 || v > max) {
            throw invalid(name, "must be between 1 and " + max);
        }
        return v;
    }
}
