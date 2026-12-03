package com.example.reactivecommerce.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.TestAuth;
import com.example.reactivecommerce.catalog.application.ProductService;
import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.shared.Money;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;

import com.example.reactivecommerce.TestcontainersConfiguration;
import com.example.reactivecommerce.catalog.api.ProductDtos.PriceChangeResponse;
import com.example.reactivecommerce.catalog.api.ProductDtos.ProductResponse;

import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

/** Catalog API end to end: functional routes through DispatcherHandler, R2DBC, and SSE over real Netty. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ProductApiIT {

    @Autowired
    WebTestClient client;

    @Autowired
    JwtTokenIssuer tokens;

    @Autowired
    ProductService products;

    @BeforeEach
    void authenticateAsAdmin() {
        client = client.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();
    }

    @LocalServerPort
    int port;

    @Test
    void createRejectsDuplicateSku() {
        String sku = uniqueSku();
        create(sku, "electronics", "10.00");
        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(productJson(sku, "electronics", "11.00"))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("A product with SKU '%s' already exists".formatted(sku));
    }

    @Test
    void categoryListingExcludesDeactivatedProducts() {
        String category = "cat-" + UUID.randomUUID().toString().substring(0, 8);
        create(uniqueSku(), category, "5.00");
        ProductResponse retired = create(uniqueSku(), category, "6.00");
        client.delete().uri("/api/v1/products/{id}", retired.id()).exchange().expectStatus().isNoContent();

        client.get().uri("/api/v1/products?category={c}&sort=price,desc", category).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.totalElements").isEqualTo(1)
                .jsonPath("$.content[0].price.amount").isEqualTo(5.00);
    }

    @Test
    void priceChangeIsPushedToSseSubscribers() {
        ProductResponse product = create(uniqueSku(), "audio", "99.00");
        WebClient http = WebClient.builder().baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();

        Mono<ServerSentEvent<PriceChangeResponse>> firstEventForProduct = http.get().uri("/api/v1/products/price-changes")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .retrieve()
                .bodyToFlux(new ParameterizedTypeReference<ServerSentEvent<PriceChangeResponse>>() {})
                .filter(e -> e.data() != null && e.data().productId().equals(product.id())) // skip heartbeats/other tests
                .next();

        // The ticker is hot: the subscriber must be connected before the change. Give the SSE
        // connection a moment to establish, then change the price.
        Mono<Void> changePrice = Mono.delay(Duration.ofMillis(500)).then(http.put()
                .uri("/api/v1/products/{id}/price", product.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 0, "price", Map.of("amount", "79.00", "currency", "EUR")))
                .retrieve()
                .toBodilessEntity()
                .then());

        StepVerifier.create(Mono.zip(firstEventForProduct, changePrice.thenReturn(true)).map(t -> t.getT1()))
                .assertNext(event -> {
                    assertThat(event.event()).isEqualTo("price-changed");
                    assertThat(event.data().oldPrice().amount()).isEqualByComparingTo("99.00");
                    assertThat(event.data().newPrice().amount()).isEqualByComparingTo("79.00");
                })
                .verifyComplete();
    }

    @Test
    void webSocketClientReceivesOnlyTheProductsItSubscribedTo() {
        ProductResponse watched = create(uniqueSku(), "audio", "50.00");
        ProductResponse ignored = create(uniqueSku(), "audio", "60.00");
        var ws = new ReactorNettyWebSocketClient();
        Sinks.One<String> firstMessage = Sinks.one();

        Mono<Void> session = ws.execute(URI.create("ws://localhost:" + port + "/ws/prices"), s -> s
                .send(Mono.just(s.textMessage("{\"productIds\":[\"" + watched.id() + "\"]}")))
                .thenMany(s.receive().map(WebSocketMessage::getPayloadAsText).take(1).doOnNext(firstMessage::tryEmitValue))
                .then()); // taking one message completes the handler, which closes the session

        // The ignored product changes first: if the filter were broken, it would be the first message
        Mono<Void> changes = Mono.delay(Duration.ofMillis(700))
                .then(changePrice(ignored.id(), "61.00"))
                .then(changePrice(watched.id(), "45.00"));

        StepVerifier.create(Mono.when(session, changes).then(firstMessage.asMono()))
                .assertNext(json -> assertThat(json).contains(watched.id().toString()).contains("45.0")
                        .doesNotContain(ignored.id().toString()))
                .expectComplete()
                .verify(Duration.ofSeconds(10));
    }

    @Test
    void malformedWebSocketMessageClosesTheSessionWithAProtocolStatus() {
        var ws = new ReactorNettyWebSocketClient();
        Sinks.One<CloseStatus> closed = Sinks.one();
        Mono<Void> session = ws.execute(URI.create("ws://localhost:" + port + "/ws/prices"), s -> s
                .send(Mono.just(s.textMessage("not json")))
                // The close frame is only processed while the client reads its inbound side
                .thenMany(s.receive())
                .then(s.closeStatus().doOnNext(closed::tryEmitValue))
                .then());
        StepVerifier.create(session.then(closed.asMono()))
                .assertNext(status -> assertThat(status.getCode()).isEqualTo(CloseStatus.NOT_ACCEPTABLE.getCode()))
                .expectComplete()
                .verify(Duration.ofSeconds(10));
    }

    private Mono<Void> changePrice(UUID id, String amount) {
        return WebClient.builder().baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build()
                .put().uri("/api/v1/products/{id}/price", id)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 0, "price", Map.of("amount", amount, "currency", "EUR")))
                .retrieve().toBodilessEntity().then();
    }

    @Test
    void cachedReadsNeverContinueOnTheRedisIoThread() {
        UUID id = products.create(uniqueSku(), "Thread probe", null, "audio", Money.of("10.00", "EUR"))
                .map(Product::id).block(Duration.ofSeconds(30));
        // Miss (Postgres, then cache put), then hit (cache get): both continuations must leave Lettuce's thread,
        // or the rest of every request runs on the app's single Redis I/O thread (Stage 9 load-test finding)
        for (String read : List.of("miss", "hit")) {
            String thread = products.get(id).map(_ -> Thread.currentThread().getName()).block(Duration.ofSeconds(5));
            assertThat(thread).as(read).doesNotStartWith("lettuce");
        }
    }

    @Test
    void malformedIdThroughTheFullStackIs400() {
        client.get().uri("/api/v1/products/not-a-uuid").exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("id");
    }

    private ProductResponse create(String sku, String category, String amount) {
        return client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(productJson(sku, category, amount))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ProductResponse.class)
                .returnResult()
                .getResponseBody();
    }

    private static Map<String, Object> productJson(String sku, String category, String amount) {
        return Map.of("sku", sku, "name", "Product " + sku, "category", category,
                "price", Map.of("amount", amount, "currency", "EUR"));
    }

    private static String uniqueSku() {
        return "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
