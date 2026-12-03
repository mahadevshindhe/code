package com.example.reactivecommerce.catalog.api;

import static com.example.reactivecommerce.platform.web.RequestParams.intQueryParam;
import static com.example.reactivecommerce.platform.web.RequestParams.invalid;
import static com.example.reactivecommerce.platform.web.RequestParams.uuidPathVariable;

import java.net.URI;
import java.time.Duration;
import java.util.UUID;

import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;

import com.example.reactivecommerce.catalog.api.ProductDtos.ChangePriceRequest;
import com.example.reactivecommerce.catalog.api.ProductDtos.CreateProductRequest;
import com.example.reactivecommerce.catalog.api.ProductDtos.PriceChangeResponse;
import com.example.reactivecommerce.catalog.api.ProductDtos.ProductResponse;
import com.example.reactivecommerce.catalog.application.ProductService;
import com.example.reactivecommerce.platform.web.RequestValidator;
import com.example.reactivecommerce.shared.paging.PageQuery;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Functional programming model: plain {@code ServerRequest -> Mono<ServerResponse>} functions.
 * What annotations do for a controller is explicit here: body decoding, validation, type
 * conversion and status codes. That costs more code but leaves no hidden behaviour.
 */
@Component
public class ProductHandler {

    static final Duration SSE_HEARTBEAT = Duration.ofSeconds(15);

    private final ProductService products;
    private final RequestValidator validator;

    public ProductHandler(ProductService products, RequestValidator validator) {
        this.products = products;
        this.validator = validator;
    }

    public Mono<ServerResponse> list(ServerRequest request) {
        PageQuery query = PageQuery.of(intQueryParam(request, "page"), intQueryParam(request, "size"),
                request.queryParam("sort").orElse(null), ProductService.SORTABLE, "name");
        return products.list(request.queryParam("category").orElse(null), query)
                .map(page -> page.map(ProductResponse::from))
                .flatMap(page -> ServerResponse.ok().bodyValue(page));
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return products.get(uuidPathVariable(request, "id"))
                .flatMap(p -> ServerResponse.ok().bodyValue(ProductResponse.from(p)));
    }

    public Mono<ServerResponse> create(ServerRequest request) {
        return request.bodyToMono(CreateProductRequest.class)
                .switchIfEmpty(Mono.error(() -> invalid("body", "must not be empty")))
                .flatMap(validator::validate)
                .flatMap(r -> products.create(r.sku(), r.name(), r.description(), r.category(), r.price().toMoney()))
                .flatMap(p -> ServerResponse.created(URI.create("/api/v1/products/" + p.id()))
                        .bodyValue(ProductResponse.from(p)));
    }

    public Mono<ServerResponse> changePrice(ServerRequest request) {
        UUID id = uuidPathVariable(request, "id");
        return request.bodyToMono(ChangePriceRequest.class)
                .switchIfEmpty(Mono.error(() -> invalid("body", "must not be empty")))
                .flatMap(validator::validate)
                .flatMap(r -> products.changePrice(id, r.version(), r.price().toMoney()))
                .flatMap(p -> ServerResponse.ok().bodyValue(ProductResponse.from(p)));
    }

    /** Pulls the supplier feed and imports it; responds when the whole stream has been consumed. */
    public Mono<ServerResponse> importFeed(ServerRequest request) {
        Integer max = intQueryParam(request, "max");
        if (max != null && (max < 1 || max > 10_000)) {
            return Mono.error(invalid("max", "must be between 1 and 10000"));
        }
        return products.importFeed(max == null ? 100 : max)
                .flatMap(result -> ServerResponse.ok().bodyValue(result));
    }

    public Mono<ServerResponse> deactivate(ServerRequest request) {
        return products.deactivate(uuidPathVariable(request, "id"))
                .then(ServerResponse.noContent().build());
    }

    /**
     * Server-Sent Events: a hot stream of price changes, merged with a heartbeat comment so
     * proxies and load balancers do not close an idle connection. When the client disconnects,
     * Netty cancels the subscription, which removes the subscriber from the sink and stops the
     * interval. Nothing leaks.
     */
    public Mono<ServerResponse> priceChanges(ServerRequest request) {
        Flux<ServerSentEvent<PriceChangeResponse>> changes = products.priceChanges()
                .map(c -> ServerSentEvent.builder(PriceChangeResponse.from(c))
                        .event("price-changed")
                        .id(c.productId() + ":" + c.changedAt().toEpochMilli())
                        .build());
        Flux<ServerSentEvent<PriceChangeResponse>> heartbeat = Flux.interval(SSE_HEARTBEAT)
                .map(_ -> ServerSentEvent.<PriceChangeResponse>builder().comment("heartbeat").build());
        return ServerResponse.ok().body(BodyInserters.fromServerSentEvents(Flux.merge(changes, heartbeat)));
    }
}
