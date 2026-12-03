package com.example.reactivecommerce.inventory.infrastructure.http;

import java.time.Duration;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.inventory.application.WarehouseGateway;
import com.example.reactivecommerce.platform.client.PartnerErrors;
import com.example.reactivecommerce.platform.client.PartnerWebClientFactory;

import reactor.core.publisher.Mono;

/** WMS adapter. A GET is idempotent, so transient failures are retried. */
@Component
class WarehouseClient implements WarehouseGateway {

    static final String PARTNER = "warehouse";

    record StockLevel(String sku, int onHand) {
    }

    private final WebClient http;

    WarehouseClient(PartnerWebClientFactory clients) {
        this.http = clients.create(PARTNER);
    }

    @Override
    public Mono<Integer> onHand(String sku) {
        return http.get().uri("/stock/{sku}", sku) // URI template: the SKU is encoded, never concatenated
                .retrieve()
                .bodyToMono(StockLevel.class)
                .map(StockLevel::onHand)
                .timeout(Duration.ofSeconds(2)) // per attempt
                .retryWhen(PartnerErrors.retryTransient())
                .onErrorMap(PartnerErrors.translate(PARTNER));
    }
}
