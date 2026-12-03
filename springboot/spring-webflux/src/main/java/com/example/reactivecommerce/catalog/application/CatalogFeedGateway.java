package com.example.reactivecommerce.catalog.application;

import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.Flux;

/** Outbound port to an external supplier's product feed (a potentially very large stream). */
public interface CatalogFeedGateway {

    record FeedItem(String sku, String name, String category, Money price) {
    }

    Flux<FeedItem> fetch(int maxItems);
}
