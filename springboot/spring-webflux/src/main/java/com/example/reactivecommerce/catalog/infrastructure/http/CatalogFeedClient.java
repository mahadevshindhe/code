package com.example.reactivecommerce.catalog.infrastructure.http;

import java.math.BigDecimal;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.catalog.application.CatalogFeedGateway;
import com.example.reactivecommerce.platform.client.PartnerErrors;
import com.example.reactivecommerce.platform.client.PartnerWebClientFactory;
import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.Flux;

/**
 * Streams an NDJSON feed with {@code bodyToFlux}. Each line is decoded and emitted as it
 * arrives, and demand from the consumer flows back as TCP backpressure. A feed of any size runs
 * in constant memory; {@code bodyToMono(List)} would hit the 1 MB maxInMemorySize instead.
 * No retry: restarting a stream mid-way would re-emit items already processed.
 */
@Component
class CatalogFeedClient implements CatalogFeedGateway {

    private static final String PARTNER = "catalog-feed";

    record FeedProduct(String sku, String name, String category, BigDecimal price, String currency) {
    }

    private final WebClient http;

    CatalogFeedClient(PartnerWebClientFactory clients) {
        this.http = clients.create(PARTNER);
    }

    @Override
    public Flux<FeedItem> fetch(int maxItems) {
        return http.get().uri("/feed?count={n}", maxItems)
                .accept(MediaType.APPLICATION_NDJSON)
                .retrieve()
                .bodyToFlux(FeedProduct.class)
                .take(maxItems) // never trust the partner to honour the limit
                .map(p -> new FeedItem(p.sku(), p.name(), p.category(), new Money(p.price(), p.currency())))
                .onErrorMap(PartnerErrors.translate(PARTNER));
    }
}
