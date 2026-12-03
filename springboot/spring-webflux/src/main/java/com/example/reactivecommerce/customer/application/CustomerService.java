package com.example.reactivecommerce.customer.application;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.reactivecommerce.customer.domain.Customer;
import com.example.reactivecommerce.customer.domain.CustomerStatus;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.shared.paging.PageQuery;
import com.example.reactivecommerce.shared.paging.PageResponse;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Customer use cases. Every method returns a cold publisher: nothing touches the database until
 * the framework subscribes, and nothing here calls {@code block()} or {@code subscribe()}.
 */
@Service
public class CustomerService {

    private static final Logger log = LoggerFactory.getLogger(CustomerService.class);

    /** Domain property names a client may sort by (each backed by an index or the primary key). */
    public static final Set<String> SORTABLE = Set.of("createdAt", "email", "fullName");

    private final CustomerRepository customers;
    private final Clock clock;

    public CustomerService(CustomerRepository customers, Clock clock) {
        this.customers = customers;
        this.clock = clock;
    }

    public Mono<Customer> register(String email, String fullName, String phone) {
        // Mono.defer: clock.instant() is read at subscription time, not at assembly time
        return Mono.defer(() -> customers.save(Customer.register(email, fullName, phone, clock.instant())))
                .doOnNext(c -> log.info("Registered customer {}", c.id()));
    }

    public Mono<Customer> get(UUID id) {
        return customers.findById(id)
                // Supplier form: the exception (and its message) is only built when the Mono is actually empty
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Customer", id)));
    }

    public Mono<PageResponse<Customer>> list(CustomerStatus status, PageQuery query) {
        // zip subscribes to both at once: the page query and the count run in parallel on two pooled connections
        return Mono.zip(customers.findPage(status, query).collectList(), customers.count(status))
                .map(pageAndTotal -> PageResponse.of(pageAndTotal.getT1(), query, pageAndTotal.getT2()));
    }

    /**
     * Optimistic locking in two layers. The explicit version check gives a clear message when the
     * client's copy is stale. The {@code @Version} predicate in the UPDATE catches the race between
     * this read and the write.
     */
    public Mono<Customer> update(UUID id, long expectedVersion, String fullName, String phone) {
        return get(id)
                .flatMap(current -> current.version() != expectedVersion
                        ? Mono.error(new ConflictException("Customer %s was modified: expected version %d but is %d"
                                .formatted(id, expectedVersion, current.version())))
                        : customers.save(current.updateProfile(fullName, phone, clock.instant())));
    }

    public Mono<Void> deactivate(UUID id) {
        return get(id)
                .filter(c -> c.status() == CustomerStatus.ACTIVE) // already inactive: idempotent no-op
                .flatMap(c -> customers.save(c.deactivate(clock.instant())))
                .doOnNext(c -> log.info("Deactivated customer {}", c.id()))
                .then();
    }

    public Flux<Customer> export() {
        return customers.streamAll();
    }
}
