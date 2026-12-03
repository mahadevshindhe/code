package com.example.reactivecommerce.catalog.api;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;
import com.example.reactivecommerce.platform.security.SecurityConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.reactivecommerce.catalog.api.ProductDtos.PriceChangeResponse;
import com.example.reactivecommerce.catalog.application.ProductService;
import com.example.reactivecommerce.catalog.domain.PriceChange;
import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.platform.web.RequestValidator;
import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Functional-endpoint slice. {@code @WebFluxTest} does not pick up RouterFunction beans by
 * itself, so the router, handler and validator are imported. Naming a non-controller type in
 * {@code controllers} selects no annotated controllers ({@code controllers = {}} means "all").
 */
@WebFluxTest(controllers = ProductHandler.class)
@Import({ProductRouter.class, ProductHandler.class, RequestValidator.class, SecurityConfiguration.class})
class ProductRouterTest {

    private static final UUID ID = UUID.fromString("7b1e2a4c-0000-4000-8000-0000000000aa");
    private static final Instant T = Instant.parse("2026-12-02T10:00:00Z");
    private static final Product KEYBOARD = new Product(ID, "KB-001", "Keyboard", null, "peripherals",
            Money.of("49.90", "EUR"), true, 0L, T, T);

    @Autowired
    WebTestClient client;

    @MockitoBean
    ProductService products;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder; // never called: mockJwt() puts the authentication in place directly

    @BeforeEach
    void authenticateAsAdmin() {
        client = client.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void createReturns201() {
        given(products.create(eq("KB-001"), eq("Keyboard"), any(), eq("peripherals"), eq(Money.of("49.90", "EUR"))))
                .willReturn(Mono.just(KEYBOARD));

        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"sku":"KB-001","name":"Keyboard","category":"peripherals","price":{"amount":49.90,"currency":"EUR"}}""")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().location("/api/v1/products/" + ID)
                .expectBody()
                .jsonPath("$.price.amount").isEqualTo(49.90)
                .jsonPath("$.price.currency").isEqualTo("EUR");
    }

    @Test
    void functionalValidationReportsAllViolationsSorted() {
        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"sku":"bad sku","name":"","category":"","price":{"amount":-1,"currency":"usd"}}""")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("VALIDATION_FAILED")
                .jsonPath("$.errors[*].field").isEqualTo(List.of("category", "name", "price.amount", "price.currency", "sku"));
        verifyNoInteractions(products);
    }

    @Test
    void wellFormedButUnknownCurrencyIs400() {
        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"sku":"KB-001","name":"Keyboard","category":"peripherals","price":{"amount":1,"currency":"XYZ"}}""")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("price.currency");
    }

    @Test
    void emptyBodyIs400() {
        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON).exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("body");
    }

    @Test
    void malformedIdIs400() {
        client.get().uri("/api/v1/products/42").exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("id");
    }

    /** Unlike annotated controllers there is no 415: a predicate that does not match means "no route". */
    @Test
    void unmatchedContentTypePredicateFallsThroughTo404() {
        client.post().uri("/api/v1/products").contentType(MediaType.TEXT_PLAIN).bodyValue("x").exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void priceChangesStreamAsServerSentEvents() {
        given(products.priceChanges()).willReturn(Flux.just(
                new PriceChange(ID, "KB-001", Money.of("49.90", "EUR"), Money.of("44.90", "EUR"), T)));

        Flux<ServerSentEvent<PriceChangeResponse>> events = client.get().uri("/api/v1/products/price-changes")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
                .returnResult(new ParameterizedTypeReference<ServerSentEvent<PriceChangeResponse>>() {})
                .getResponseBody();

        StepVerifier.create(events)
                .assertNext(e -> {
                    assertThat(e.event()).isEqualTo("price-changed");
                    assertThat(e.data().newPrice().amount()).isEqualByComparingTo("44.90");
                })
                .thenCancel() // the heartbeat keeps the stream open forever: the client cancels
                .verify();
    }
}
