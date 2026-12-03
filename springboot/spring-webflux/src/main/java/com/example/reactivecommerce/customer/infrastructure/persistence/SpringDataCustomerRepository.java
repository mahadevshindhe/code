package com.example.reactivecommerce.customer.infrastructure.persistence;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.data.repository.reactive.ReactiveSortingRepository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Derived queries: Spring Data builds the SQL from the method names when the app starts. */
interface SpringDataCustomerRepository
        extends ReactiveCrudRepository<CustomerEntity, UUID>, ReactiveSortingRepository<CustomerEntity, UUID> {

    /** {@code Pageable} adds LIMIT/OFFSET and ORDER BY. A reactive repo returns Flux, not Page: the count is a separate query. */
    Flux<CustomerEntity> findAllBy(Pageable pageable);

    Flux<CustomerEntity> findByStatus(String status, Pageable pageable);

    Mono<Long> countByStatus(String status);

    @Override
    Flux<CustomerEntity> findAll(Sort sort);
}
