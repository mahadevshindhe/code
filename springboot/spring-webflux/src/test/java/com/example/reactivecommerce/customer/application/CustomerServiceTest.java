package com.example.reactivecommerce.customer.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.reactivecommerce.customer.domain.Customer;
import com.example.reactivecommerce.customer.domain.CustomerStatus;
import com.example.reactivecommerce.platform.error.BusinessRuleException;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Use-case logic with the port mocked: no Spring, no database, milliseconds per test. */
@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Mock
    CustomerRepository repository;

    private CustomerService service() {
        return new CustomerService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Customer alice(CustomerStatus status, long version) {
        return new Customer(ID, "alice@example.com", "Alice", null, status, version, CREATED, CREATED);
    }

    @Test
    void registerIsLazyUntilSubscribed() {
        Mono<Customer> pending = service().register("Alice@Example.com ", "Alice", null);
        verifyNoInteractions(repository); // assembly alone touches nothing

        given(repository.save(any())).willAnswer(inv -> Mono.just(inv.getArgument(0)));
        StepVerifier.create(pending)
                .assertNext(c -> {
                    assertThat(c.email()).isEqualTo("alice@example.com"); // canonical form
                    assertThat(c.createdAt()).isEqualTo(NOW);
                    assertThat(c.status()).isEqualTo(CustomerStatus.ACTIVE);
                })
                .verifyComplete();
    }

    @Test
    void missingCustomerIsNotFound() {
        given(repository.findById(ID)).willReturn(Mono.empty());
        StepVerifier.create(service().get(ID)).expectError(ResourceNotFoundException.class).verify();
    }

    @Test
    void staleVersionIsRejectedWithoutWriting() {
        given(repository.findById(ID)).willReturn(Mono.just(alice(CustomerStatus.ACTIVE, 3)));

        StepVerifier.create(service().update(ID, 2, "Alice B", null))
                .expectErrorSatisfies(e -> assertThat(e).isInstanceOf(ConflictException.class).hasMessageContaining("expected version 2 but is 3"))
                .verify();
        verify(repository, never()).save(any());
    }

    @Test
    void updateStampsTheClockAndKeepsTheVersionForTheLockingPredicate() {
        given(repository.findById(ID)).willReturn(Mono.just(alice(CustomerStatus.ACTIVE, 3)));
        given(repository.save(any())).willAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service().update(ID, 3, "Alice B", "+31 6 1234 5678"))
                .assertNext(c -> {
                    assertThat(c.fullName()).isEqualTo("Alice B");
                    assertThat(c.updatedAt()).isEqualTo(NOW);
                    assertThat(c.version()).isEqualTo(3L); // the adapter's @Version predicate checks this value
                })
                .verifyComplete();
    }

    @Test
    void inactiveCustomerCannotBeUpdated() {
        given(repository.findById(ID)).willReturn(Mono.just(alice(CustomerStatus.INACTIVE, 1)));
        StepVerifier.create(service().update(ID, 1, "X", null)).expectError(BusinessRuleException.class).verify();
    }

    @Test
    void deactivateIsIdempotent() {
        given(repository.findById(ID)).willReturn(Mono.just(alice(CustomerStatus.INACTIVE, 1)));
        StepVerifier.create(service().deactivate(ID)).verifyComplete();
        verify(repository, never()).save(any());
    }
}
