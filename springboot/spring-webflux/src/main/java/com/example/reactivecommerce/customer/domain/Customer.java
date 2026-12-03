package com.example.reactivecommerce.customer.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.example.reactivecommerce.platform.error.BusinessRuleException;

/**
 * Customer aggregate. An immutable record: every state change returns a new instance, so a
 * Customer can be shared across reactive operators and threads without synchronisation.
 * No Spring or persistence types appear here.
 *
 * @param id      {@code null} until persisted (the database generates it)
 * @param version optimistic-locking version; {@code null} until persisted
 */
public record Customer(UUID id, String email, String fullName, String phone, CustomerStatus status,
                       Long version, Instant createdAt, Instant updatedAt) {

    public Customer {
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        email = email.trim().toLowerCase(Locale.ROOT); // one canonical form, so the unique constraint works
        fullName = fullName.trim();
    }

    public static Customer register(String email, String fullName, String phone, Instant now) {
        return new Customer(null, email, fullName, phone, CustomerStatus.ACTIVE, null, now, now);
    }

    public Customer updateProfile(String newFullName, String newPhone, Instant now) {
        if (status == CustomerStatus.INACTIVE) {
            throw new BusinessRuleException("An inactive customer cannot be updated");
        }
        return new Customer(id, email, newFullName, newPhone, status, version, createdAt, now);
    }

    /** Idempotent: deactivating an inactive customer changes nothing. */
    public Customer deactivate(Instant now) {
        return status == CustomerStatus.INACTIVE
                ? this
                : new Customer(id, email, fullName, phone, CustomerStatus.INACTIVE, version, createdAt, now);
    }
}
