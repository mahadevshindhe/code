package com.example.reactivecommerce.customer.api;

import java.time.Instant;
import java.util.UUID;

import com.example.reactivecommerce.customer.domain.Customer;
import com.example.reactivecommerce.customer.domain.CustomerStatus;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** API contract of the customer resource: immutable records, separate from domain and entity. */
public final class CustomerDtos {

    private static final String PHONE = "^\\+?[0-9 ()-]{6,32}$";

    private CustomerDtos() {
    }

    public record RegisterCustomerRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 200) String fullName,
            @Pattern(regexp = PHONE, message = "must be a valid phone number") String phone) {
    }

    /** {@code version} is the value the client last read: the update is rejected if it is stale. */
    public record UpdateCustomerRequest(
            @NotNull Long version,
            @NotBlank @Size(max = 200) String fullName,
            @Pattern(regexp = PHONE, message = "must be a valid phone number") String phone) {
    }

    public record CustomerResponse(UUID id, String email, String fullName, String phone, CustomerStatus status,
                                   long version, Instant createdAt, Instant updatedAt) {

        static CustomerResponse from(Customer c) {
            return new CustomerResponse(c.id(), c.email(), c.fullName(), c.phone(), c.status(),
                    c.version(), c.createdAt(), c.updatedAt());
        }
    }
}
