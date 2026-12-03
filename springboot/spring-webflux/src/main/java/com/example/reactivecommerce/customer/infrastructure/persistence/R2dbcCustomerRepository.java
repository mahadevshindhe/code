package com.example.reactivecommerce.customer.infrastructure.persistence;

import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import com.example.reactivecommerce.customer.application.CustomerRepository;
import com.example.reactivecommerce.customer.domain.Customer;
import com.example.reactivecommerce.customer.domain.CustomerStatus;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.shared.paging.PageQuery;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adapter (hexagonal architecture): implements the application's port with Spring Data R2DBC. */
@Repository
class R2dbcCustomerRepository implements CustomerRepository {

    private final SpringDataCustomerRepository repository;

    R2dbcCustomerRepository(SpringDataCustomerRepository repository) {
        this.repository = repository;
    }

    @Override
    public Mono<Customer> findById(UUID id) {
        return repository.findById(id).map(R2dbcCustomerRepository::toDomain);
    }

    @Override
    public Mono<Customer> save(Customer customer) {
        return repository.save(toEntity(customer))
                .map(R2dbcCustomerRepository::toDomain)
                // Unique violation on email (SQLState 23505), translated by Spring to DuplicateKeyException.
                // The adapter knows about constraints; the use case only sees a domain-level conflict.
                .onErrorMap(DuplicateKeyException.class,
                        e -> new ConflictException("A customer with email '%s' already exists".formatted(customer.email()), e));
    }

    @Override
    public Flux<Customer> findPage(CustomerStatus status, PageQuery query) {
        PageRequest page = PageRequest.of(query.page(), query.size(), sort(query));
        Flux<CustomerEntity> rows = status == null
                ? repository.findAllBy(page)
                : repository.findByStatus(status.name(), page);
        return rows.map(R2dbcCustomerRepository::toDomain);
    }

    @Override
    public Mono<Long> count(CustomerStatus status) {
        return status == null ? repository.count() : repository.countByStatus(status.name());
    }

    @Override
    public Flux<Customer> streamAll() {
        return repository.findAll(Sort.by("createdAt", "id")).map(R2dbcCustomerRepository::toDomain);
    }

    private static Sort sort(PageQuery query) {
        Sort primary = Sort.by(query.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC, query.sortField());
        return primary.and(Sort.by("id")); // unique tie-breaker: stable pages when sort values repeat
    }

    private static Customer toDomain(CustomerEntity e) {
        return new Customer(e.id(), e.email(), e.fullName(), e.phone(), CustomerStatus.valueOf(e.status()),
                e.version(), e.createdAt(), e.updatedAt());
    }

    private static CustomerEntity toEntity(Customer c) {
        return new CustomerEntity(c.id(), c.email(), c.fullName(), c.phone(), c.status().name(),
                c.version(), c.createdAt(), c.updatedAt());
    }
}
