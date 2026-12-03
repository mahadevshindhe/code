package com.example.reactivecommerce.inventory.application;

import reactor.core.publisher.Mono;

/** Outbound port to the external warehouse management system (WMS). */
public interface WarehouseGateway {

    /** Physical on-hand quantity the warehouse reports for a SKU. */
    Mono<Integer> onHand(String sku);
}
