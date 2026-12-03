package com.example.reactivecommerce.catalog.api;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;

import com.example.reactivecommerce.catalog.api.ProductDtos.PriceChangeResponse;
import com.example.reactivecommerce.catalog.application.ProductService;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Live prices over WebSocket. The difference from the SSE endpoint is that this one is
 * bidirectional: the client sends {@code {"productIds":[...]}} (an empty list means all products)
 * and can change its subscription at any time without reconnecting.
 *
 * <ul>
 *   <li>{@code switchMap}: each new subscription message replaces the previous filter. The old
 *       inner stream is cancelled, so there is never more than one filter per session.</li>
 *   <li>{@code takeUntilOther(closeStatus())}: when the client goes away, the outbound stream
 *       ends and its subscription to the hot price ticker is cancelled. Nothing leaks per
 *       connection.</li>
 *   <li>Input is untrusted: messages are size-capped, and malformed or oversized ones close the
 *       session with 1003 / 1009 instead of throwing.</li>
 *   <li>Public data, no auth: browsers cannot set an Authorization header on a WebSocket. A
 *       private feed would take a short-lived token in the first message, and would check the
 *       Origin header against cross-site WebSocket hijacking.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
class PriceWebSocketHandler implements WebSocketHandler {

    static final String PATH = "/ws/prices";
    private static final int MAX_MESSAGE_CHARS = 8_192;
    private static final int MAX_PRODUCTS = 100;
    private static final Logger log = LoggerFactory.getLogger(PriceWebSocketHandler.class);

    record Subscribe(List<UUID> productIds) {
    }

    /** Signals a client protocol violation; carries the close status to send. */
    private static final class ProtocolViolation extends RuntimeException {
        private final CloseStatus status;

        ProtocolViolation(CloseStatus status, String reason) {
            super(reason, null, false, false);
            this.status = status;
        }
    }

    private final ProductService products;
    private final JsonMapper json;

    PriceWebSocketHandler(ProductService products, JsonMapper json) {
        this.products = products;
        this.json = json;
    }

    /** URL mapping with an order ahead of the annotated and functional handler mappings. */
    @Bean
    HandlerMapping priceWebSocketMapping() {
        return new SimpleUrlHandlerMapping(Map.of(PATH, this), -1);
    }

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        Flux<WebSocketMessage> outbound = session.receive()
                .map(WebSocketMessage::getPayloadAsText)
                // Parse INSIDE the inner stream. An error on the main stream would cancel
                // session.receive(), and Reactor Netty treats a cancelled inbound as the connection
                // going away: it aborts the socket (1006) before any close frame can be sent.
                .switchMap(text -> Mono.fromCallable(() -> parse(text))
                        .flatMapMany(ids -> products.priceChanges()
                                .filter(change -> ids.isEmpty() || ids.contains(change.productId()))
                                .map(change -> session.textMessage(json.writeValueAsString(PriceChangeResponse.from(change)))))
                        .onErrorResume(ProtocolViolation.class, e -> {
                            log.debug("Closing WebSocket {}: {}", session.getId(), e.getMessage());
                            return session.close(e.status.withReason(e.getMessage())).thenMany(Flux.empty());
                        }))
                .takeUntilOther(session.closeStatus());

        return session.send(outbound);
    }

    private Set<UUID> parse(String text) {
        if (text.length() > MAX_MESSAGE_CHARS) {
            throw new ProtocolViolation(CloseStatus.TOO_BIG_TO_PROCESS, "message too large");
        }
        try {
            Subscribe subscribe = json.readValue(text, Subscribe.class);
            List<UUID> ids = subscribe.productIds() == null ? List.of() : subscribe.productIds();
            if (ids.size() > MAX_PRODUCTS) {
                throw new ProtocolViolation(CloseStatus.POLICY_VIOLATION, "at most " + MAX_PRODUCTS + " products");
            }
            return Set.copyOf(ids);
        } catch (JacksonException e) {
            throw new ProtocolViolation(CloseStatus.NOT_ACCEPTABLE, "expected {\"productIds\":[...]}");
        }
    }
}
