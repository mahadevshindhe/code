package com.example.reactivecommerce.customer.application;

import java.util.UUID;

import com.example.reactivecommerce.customer.domain.Customer;
import com.example.reactivecommerce.customer.domain.CustomerStatus;
import com.example.reactivecommerce.shared.paging.PageQuery;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Outbound port (hexagonal architecture). The application layer depends on this interface; the
 * R2DBC adapter in {@code infrastructure} implements it. Swapping the store, or faking it in a
 * unit test, does not touch the use cases.
 *
 * <p>Contract for {@link #save}: a new customer (null id) is inserted. An existing customer is
 * updated only if its version still matches; otherwise the returned Mono fails with
 * {@code OptimisticLockingFailureException}, or with {@code ConflictException} for a duplicate email.
 */
public interface CustomerRepository {

    Mono<Customer> findById(UUID id);

    Mono<Customer> save(Customer customer);

    /** @param status {@code null} for all statuses */
    Flux<Customer> findPage(CustomerStatus status, PageQuery query);

    /** @param status {@code null} for all statuses */
    Mono<Long> count(CustomerStatus status);

    /** Every customer, oldest first, streamed row by row. */
    Flux<Customer> streamAll();
}
