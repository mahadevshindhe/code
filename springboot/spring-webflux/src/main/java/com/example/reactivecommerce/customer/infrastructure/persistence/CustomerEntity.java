package com.example.reactivecommerce.customer.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Persistence model, kept separate from the domain {@code Customer} so table design and domain
 * design can evolve independently, and never returned from the API. Columns map by Spring Data's
 * default snake_case naming ({@code fullName -> full_name}).
 *
 * <p>{@code @Version} does two jobs. A null version marks the entity as new (INSERT). On UPDATE,
 * Spring Data adds {@code WHERE version = ?} and fails with OptimisticLockingFailureException
 * when no row matches. The {@code with*} methods let Spring Data set the generated id and the
 * incremented version on this immutable record.
 */
@Table("customers")
record CustomerEntity(@Id UUID id, String email, String fullName, String phone, String status,
                      @Version Long version, Instant createdAt, Instant updatedAt) {

    CustomerEntity withId(UUID newId) {
        return new CustomerEntity(newId, email, fullName, phone, status, version, createdAt, updatedAt);
    }

    CustomerEntity withVersion(Long newVersion) {
        return new CustomerEntity(id, email, fullName, phone, status, newVersion, createdAt, updatedAt);
    }
}
