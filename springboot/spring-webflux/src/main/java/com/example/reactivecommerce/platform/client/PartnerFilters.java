package com.example.reactivecommerce.platform.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;

import com.example.reactivecommerce.platform.web.CorrelationId;

/**
 * {@link ExchangeFilterFunction}s: the WebClient counterpart of a servlet filter or an
 * OkHttp interceptor. They wrap every exchange of the client they are registered on.
 */
final class PartnerFilters {

    private static final Logger log = LoggerFactory.getLogger(PartnerFilters.class);

    private PartnerFilters() {
    }

    /**
     * Copies the caller's correlation ID from the Reactor Context onto the outgoing request.
     * The ID is read when the request executes, not when the WebClient is built. That is why
     * it must live in the Context: a ThreadLocal read here would see whatever request last
     * used this thread.
     */
    static ExchangeFilterFunction correlationId() {
        return (request, next) -> CorrelationId.current()
                .map(id -> ClientRequest.from(request).header(CorrelationId.HEADER, id).build())
                .defaultIfEmpty(request)
                .flatMap(next::exchange);
    }

    /**
     * Logs method, URL, status and latency. Bodies are not logged: they may hold card data or
     * personal data, and logging them would force every response into memory.
     */
    static ExchangeFilterFunction logging(String partner) {
        return (request, next) -> {
            long start = System.nanoTime();
            return next.exchange(request)
                    .doOnNext(response -> log.debug("partner={} {} {} -> {} in {} ms", partner, request.method(),
                            request.url().getPath(), response.statusCode().value(), (System.nanoTime() - start) / 1_000_000))
                    .doOnError(error -> log.debug("partner={} {} {} failed after {} ms: {}", partner, request.method(),
                            request.url().getPath(), (System.nanoTime() - start) / 1_000_000, error.toString()));
        };
    }
}
