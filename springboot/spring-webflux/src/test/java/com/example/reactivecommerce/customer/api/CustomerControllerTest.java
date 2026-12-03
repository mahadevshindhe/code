package com.example.reactivecommerce.customer.api;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;
import com.example.reactivecommerce.platform.security.SecurityConfiguration;
import org.springframework.context.annotation.Import;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.reactivecommerce.customer.api.CustomerDtos.CustomerResponse;
import com.example.reactivecommerce.customer.application.CustomerService;
import com.example.reactivecommerce.customer.domain.Customer;
import com.example.reactivecommerce.customer.domain.CustomerStatus;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.shared.paging.PageQuery;
import com.example.reactivecommerce.shared.paging.PageResponse;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Web-layer slice: the real controller, codecs, validation, WebFilters and error handler, with
 * the use case mocked. It verifies the HTTP contract (status, headers, JSON shape) without a
 * database.
 */
@WebFluxTest(CustomerController.class)
@Import({SecurityConfiguration.class, CustomerAccess.class}) // the real rules, including @PreAuthorize
class CustomerControllerTest {

    private static final UUID ID = UUID.fromString("7b1e2a4c-0000-4000-8000-000000000001");
    private static final Instant T = Instant.parse("2026-12-02T10:00:00Z");
    private static final Customer ALICE = new Customer(ID, "alice@example.com", "Alice", null, CustomerStatus.ACTIVE, 0L, T, T);

    @Autowired
    WebTestClient client;

    @MockitoBean
    CustomerService customers;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder; // never called: mockJwt() puts the authentication in place directly

    @BeforeEach
    void authenticateAsAdmin() {
        client = client.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void registerReturns201WithLocation() {
        given(customers.register("alice@example.com", "Alice", null)).willReturn(Mono.just(ALICE));

        client.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"alice@example.com","fullName":"Alice"}""")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().location("/api/v1/customers/" + ID)
                .expectBody()
                .jsonPath("$.id").isEqualTo(ID.toString())
                .jsonPath("$.version").isEqualTo(0)
                .jsonPath("$.createdAt").isEqualTo("2026-12-02T10:00:00Z");
    }

    @Test
    void invalidBodyIsRejectedBeforeTheUseCase() {
        client.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"not-an-email","fullName":"","phone":"call me"}""")
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("VALIDATION_FAILED")
                .jsonPath("$.errors.length()").isEqualTo(3)
                .jsonPath("$.errors[?(@.field == 'email')]").exists()
                .jsonPath("$.errors[?(@.field == 'fullName')]").exists()
                .jsonPath("$.errors[?(@.field == 'phone')].message").isEqualTo("must be a valid phone number");
        verifyNoInteractions(customers);
    }

    @Test
    void unknownCustomerIs404() {
        given(customers.get(ID)).willReturn(Mono.error(new ResourceNotFoundException("Customer", ID)));
        client.get().uri("/api/v1/customers/{id}", ID).exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.errorCode").isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    void malformedIdIs400NotA500() {
        client.get().uri("/api/v1/customers/not-a-uuid").exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errorCode").isEqualTo("BAD_REQUEST");
    }

    @Test
    void listValidatesPagingParameters() {
        client.get().uri("/api/v1/customers?size=500&sort=passwordHash").exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("VALIDATION_FAILED")
                .jsonPath("$.errors[0].field").isEqualTo("size")
                .jsonPath("$.errors[1].field").isEqualTo("sort");
    }

    @Test
    void listReturnsThePageEnvelope() {
        PageQuery query = new PageQuery(0, 20, "createdAt", false);
        given(customers.list(isNull(), eq(query))).willReturn(Mono.just(PageResponse.of(List.of(ALICE), query, 1)));

        client.get().uri("/api/v1/customers").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].email").isEqualTo("alice@example.com")
                .jsonPath("$.totalElements").isEqualTo(1)
                .jsonPath("$.totalPages").isEqualTo(1);
    }

    @Test
    void unknownStatusFilterIs400() {
        client.get().uri("/api/v1/customers?status=DELETED").exchange().expectStatus().isBadRequest();
    }

    @Test
    void staleUpdateIs409() {
        given(customers.update(eq(ID), anyLong(), any(), any())).willReturn(Mono.error(new ConflictException("stale")));
        client.put().uri("/api/v1/customers/{id}", ID).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"version":0,"fullName":"Alice B"}""")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.errorCode").isEqualTo("CONFLICT");
    }

    @Test
    void deactivateReturns204() {
        given(customers.deactivate(ID)).willReturn(Mono.empty());
        client.delete().uri("/api/v1/customers/{id}", ID).exchange().expectStatus().isNoContent();
    }

    @Test
    void exportStreamsNdjson() {
        given(customers.export()).willReturn(Flux.just(ALICE, ALICE));

        Flux<CustomerResponse> body = client.get().uri("/api/v1/customers/export")
                .accept(MediaType.APPLICATION_NDJSON)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_NDJSON)
                .returnResult(CustomerResponse.class)
                .getResponseBody();

        StepVerifier.create(body).expectNextCount(2).verifyComplete();
    }

    @Test
    void customerCanReadOwnRecord() {
        given(customers.get(ID)).willReturn(Mono.just(ALICE));
        client.mutateWith(mockJwt().jwt(j -> j.claim("customer_id", ID.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .get().uri("/api/v1/customers/{id}", ID).exchange()
                .expectStatus().isOk();
    }

    @Test
    void customerCannotReadAnotherCustomersRecord() {
        client.mutateWith(mockJwt().jwt(j -> j.claim("customer_id", UUID.randomUUID().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .get().uri("/api/v1/customers/{id}", ID).exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.errorCode").isEqualTo("ACCESS_DENIED");
        verifyNoInteractions(customers); // @PreAuthorize runs before the method body
    }
}
