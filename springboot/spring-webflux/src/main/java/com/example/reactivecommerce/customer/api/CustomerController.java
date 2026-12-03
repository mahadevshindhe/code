package com.example.reactivecommerce.customer.api;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.customer.api.CustomerDtos.CustomerResponse;
import com.example.reactivecommerce.customer.api.CustomerDtos.RegisterCustomerRequest;
import com.example.reactivecommerce.customer.api.CustomerDtos.UpdateCustomerRequest;
import com.example.reactivecommerce.customer.application.CustomerService;
import com.example.reactivecommerce.customer.domain.CustomerStatus;
import com.example.reactivecommerce.shared.paging.PageQuery;
import com.example.reactivecommerce.shared.paging.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Annotated programming model (ADR-012). A thin adapter: it parses and validates HTTP, calls one
 * use case and maps the result to DTOs. The framework subscribes to the returned publisher;
 * the controller never blocks or subscribes.
 */
@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customers", description = "Annotated controller example")
public class CustomerController {

    private final CustomerService customers;

    public CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @Operation(summary = "Register a customer")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<CustomerResponse>> register(@Valid @RequestBody Mono<RegisterCustomerRequest> body) {
        // A Mono body is decoded lazily, as part of the pipeline. @Valid still applies:
        // a violation becomes an error signal (WebExchangeBindException), not a thrown exception.
        return body
                .flatMap(req -> customers.register(req.email(), req.fullName(), req.phone()))
                .map(CustomerResponse::from)
                .map(c -> ResponseEntity.created(URI.create("/api/v1/customers/" + c.id())).body(c));
    }

    @Operation(summary = "Get a customer")
    @PreAuthorize("@customerAccess.isSelfOrAdmin(authentication, #id)")
    @GetMapping("/{id}")
    public Mono<CustomerResponse> get(@PathVariable UUID id) {
        return customers.get(id).map(CustomerResponse::from);
    }

    @Operation(summary = "List customers (offset pagination)")
    @GetMapping
    public Mono<PageResponse<CustomerResponse>> list(@RequestParam(required = false) CustomerStatus status,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size,
                                                     @RequestParam(required = false) String sort) {
        PageQuery query = PageQuery.of(page, size, sort, CustomerService.SORTABLE, "createdAt,desc");
        return customers.list(status, query).map(p -> p.map(CustomerResponse::from));
    }

    @Operation(summary = "Update a customer's profile (optimistic locking via version)")
    @PreAuthorize("@customerAccess.isSelfOrAdmin(authentication, #id)")
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Mono<CustomerResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateCustomerRequest req) {
        return customers.update(id, req.version(), req.fullName(), req.phone()).map(CustomerResponse::from);
    }

    @Operation(summary = "Deactivate a customer (soft delete, idempotent)")
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deactivate(@PathVariable UUID id) {
        return customers.deactivate(id).thenReturn(ResponseEntity.noContent().build());
    }

    /**
     * Streams every customer as newline-delimited JSON. Each row is written as soon as it is read,
     * so memory stays flat however many rows there are. A JSON array response
     * ({@code collectList()}) would buffer them all first.
     */
    @Operation(summary = "Export all customers as NDJSON stream")
    @GetMapping(path = "/export", produces = MediaType.APPLICATION_NDJSON_VALUE)
    public Flux<CustomerResponse> export() {
        return customers.export().map(CustomerResponse::from);
    }
}
