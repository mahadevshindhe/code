package com.architect.orm.lab09;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

public interface StockItemRepository extends ReactiveCrudRepository<StockItem, Long> {

    Mono<StockItem> findBySku(String sku);
}
