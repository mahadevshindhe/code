package com.example.reactivecommerce.catalog.infrastructure.persistence;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

interface SpringDataProductRepository extends ReactiveCrudRepository<ProductEntity, UUID> {

    Flux<ProductEntity> findByActiveTrue(Pageable pageable);

    Flux<ProductEntity> findByCategoryAndActiveTrue(String category, Pageable pageable);

    Mono<Long> countByActiveTrue();

    Mono<Long> countByCategoryAndActiveTrue(String category);
}
