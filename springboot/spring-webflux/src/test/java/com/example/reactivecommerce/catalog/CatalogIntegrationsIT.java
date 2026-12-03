package com.example.reactivecommerce.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.TestAuth;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.TestcontainersConfiguration;
import com.example.reactivecommerce.catalog.api.ProductDtos.ProductResponse;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Catalog against MongoDB (reviews, aggregation, change stream), Redis (cache-aside) and the feed partner. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CatalogIntegrationsIT {

    @Autowired
    WebTestClient client;

    @Autowired
    JwtTokenIssuer tokens;

    @BeforeEach
    void authenticateAsAdmin() {
        client = client.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();
    }

    @Autowired
    ReactiveStringRedisTemplate redis;

    @LocalServerPort
    int port;

    @Test
    void reviewsAreStoredInMongoAndAggregated() {
        UUID product = createProduct();
        review(product, 5).expectStatus().isCreated();
        review(product, 4).expectStatus().isCreated();
        Object newestCreatedAt = review(product, 4).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("createdAt");

        client.get().uri("/api/v1/products/{id}/rating", product).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.reviews").isEqualTo(3).jsonPath("$.average").isEqualTo(4.33);
        client.get().uri("/api/v1/products/{id}/reviews?limit=2", product).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].createdAt").isEqualTo(newestCreatedAt); // what POST returned is what Mongo stored
    }

    @Test
    void reviewForUnknownProductIs404AndInvalidRatingIs400() {
        review(UUID.randomUUID(), 5).expectStatus().isNotFound();
        review(createProduct(), 6).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("rating");
    }

    @Test
    void newReviewsArriveThroughTheMongoChangeStream() {
        UUID product = createProduct();
        WebClient http = WebClient.builder().baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();

        Mono<ServerSentEvent<Map<String, Object>>> firstForProduct = http.get().uri("/api/v1/reviews/live")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .retrieve()
                .bodyToFlux(new ParameterizedTypeReference<ServerSentEvent<Map<String, Object>>>() {})
                .filter(e -> e.data() != null && product.toString().equals(e.data().get("productId")))
                .next();
        // The change stream only sees inserts after it opened: let it connect first
        Mono<Void> write = Mono.delay(Duration.ofSeconds(1)).then(http.post()
                .uri("/api/v1/products/{id}/reviews", product).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, TestAuth.customer(tokens, UUID.randomUUID()))
                .bodyValue(Map.of("author", "Ada", "rating", 5, "comment", "Great"))
                .retrieve().toBodilessEntity().then());

        StepVerifier.create(Mono.zip(firstForProduct, write.thenReturn(true)).map(t -> t.getT1()))
                .assertNext(e -> {
                    assertThat(e.event()).isEqualTo("review");
                    assertThat(e.data()).containsEntry("author", "Ada").containsEntry("rating", 5);
                })
                .expectComplete()
                .verify(Duration.ofSeconds(10));
    }

    @Test
    void productReadsAreCachedInRedisAndEvictedOnWrite() {
        UUID product = createProduct();
        String key = "catalog:product:" + product;

        client.get().uri("/api/v1/products/{id}", product).exchange().expectStatus().isOk();
        StepVerifier.create(redis.hasKey(key)).expectNext(true).verifyComplete();

        client.put().uri("/api/v1/products/{id}/price", product).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 0, "price", Map.of("amount", "20.00", "currency", "EUR")))
                .exchange().expectStatus().isOk();
        StepVerifier.create(redis.hasKey(key)).expectNext(false).verifyComplete();
        client.get().uri("/api/v1/products/{id}", product).exchange()
                .expectBody().jsonPath("$.price.amount").isEqualTo(20.00); // fresh, not the stale cached price
    }

    @Test
    void feedImportStreamsThePartnerFeedAndIsRerunnable() {
        client.post().uri("/api/v1/products/import?max=50").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.imported").isEqualTo(50).jsonPath("$.skipped").isEqualTo(0);
        client.post().uri("/api/v1/products/import?max=50").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.imported").isEqualTo(0).jsonPath("$.skipped").isEqualTo(50);
    }

    @Test
    void shippingQuotesGatherConcurrentlyWithinTheBudget() {
        long start = System.nanoTime();
        client.get().uri("/api/v1/shipping/quotes?weightGrams=1200").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.quotes.length()").isEqualTo(2)
                .jsonPath("$.quotes[0].carrier").isEqualTo("fastship") // cheapest first
                .jsonPath("$.unavailable[0]").isEqualTo("brokenpost")
                .jsonPath("$.unavailable[1]").isEqualTo("slowpost");
        // slowpost takes 3 s; the 800 ms budget caps the whole call (sequential calls would take > 3 s)
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(2500));
    }

    private WebTestClient.ResponseSpec review(UUID product, int rating) {
        return client.post().uri("/api/v1/products/{id}/reviews", product).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, TestAuth.customer(tokens, UUID.randomUUID())) // reviews need the CUSTOMER role
                .bodyValue(Map.of("author", "Tester", "rating", rating))
                .exchange();
    }

    private UUID createProduct() {
        String sku = "CAT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("sku", sku, "name", "Product " + sku, "category", "catalog-it",
                        "price", Map.of("amount", "10.00", "currency", "EUR")))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ProductResponse.class).returnResult().getResponseBody().id();
    }
}
