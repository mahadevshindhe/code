package com.example.reactivecommerce.inventory;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.TestAuth;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.TestcontainersConfiguration;
import com.example.reactivecommerce.catalog.api.ProductDtos.ProductResponse;

import reactor.core.publisher.Flux;

/** Inventory end to end: R2DBC transactions, atomic conditional updates, the 1:N aggregate, and a WebClient partner. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class InventoryApiIT {

    @Autowired
    WebTestClient client;

    @Autowired
    JwtTokenIssuer tokens;

    @BeforeEach
    void authenticateAsAdmin() {
        client = client.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();
    }

    @LocalServerPort
    int port;

    @Test
    void restockingAnUnknownProductIs404() {
        client.post().uri("/api/v1/inventory/{id}/restock", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("quantity", 5))
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void reservationIsAllOrNothing() {
        UUID plenty = productWithStock(5);
        UUID scarce = productWithStock(1);

        reserve(UUID.randomUUID(), Map.of(plenty, 2, scarce, 2))
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.detail").isEqualTo("Insufficient stock for product %s: requested 2".formatted(scarce));

        // The line for 'plenty' was reserved before 'scarce' failed (or after: canonical order); either way the rollback undid it
        stock(plenty).jsonPath("$.reserved").isEqualTo(0).jsonPath("$.available").isEqualTo(5);
        stock(scarce).jsonPath("$.reserved").isEqualTo(0);
    }

    @Test
    void reservationIsIdempotentPerOrderAndReleaseIsCompensating() {
        UUID product = productWithStock(10);
        UUID order = UUID.randomUUID();

        String firstId = reserve(order, Map.of(product, 3)).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        reserve(order, Map.of(product, 3)).expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo(firstId); // replay: same reservation
        stock(product).jsonPath("$.reserved").isEqualTo(3);  // reserved once, not twice

        client.delete().uri("/api/v1/inventory/reservations/{o}", order).exchange().expectStatus().isNoContent();
        client.delete().uri("/api/v1/inventory/reservations/{o}", order).exchange().expectStatus().isNoContent();
        stock(product).jsonPath("$.reserved").isEqualTo(0).jsonPath("$.onHand").isEqualTo(10);
        client.get().uri("/api/v1/inventory/reservations/{o}", order).exchange()
                .expectBody().jsonPath("$.status").isEqualTo("RELEASED").jsonPath("$.lines[0].quantity").isEqualTo(3);
    }

    @Test
    void concurrentReservationsNeverOversell() {
        UUID product = productWithStock(10);
        WebClient http = WebClient.builder().baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();

        List<Integer> statuses = Flux.range(0, 25)
                .flatMap(_ -> http.post().uri("/api/v1/inventory/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("orderId", UUID.randomUUID(), "lines", List.of(Map.of("productId", product, "quantity", 1))))
                        .exchangeToMono(r -> r.releaseBody().thenReturn(r.statusCode().value())), 25)
                .collectList()
                .block(); // test code only: the test thread waits for the result

        assertThat(statuses).filteredOn(s -> s == 201).hasSize(10);
        assertThat(statuses).filteredOn(s -> s == 422).hasSize(15);
        stock(product).jsonPath("$.available").isEqualTo(0);
    }

    @Test
    void syncReadsOnHandFromTheWarehousePartner() {
        String sku = "WH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        UUID product = createProduct(sku);
        client.put().uri("/api/v1/inventory/{id}/sync", product).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.onHand").isEqualTo(Math.floorMod(sku.hashCode(), 100) + 1);
    }

    @Test
    void unavailableWarehouseIs503AfterRetries() {
        UUID product = createProduct("FAIL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        client.put().uri("/api/v1/inventory/{id}/sync", product).exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("EXTERNAL_SERVICE_UNAVAILABLE")
                .jsonPath("$.detail").isEqualTo("warehouse: responded 503 Service Unavailable");
    }

    @Test
    void lowStockValidatesItsParameters() {
        client.get().uri("/api/v1/inventory/low-stock?limit=0").exchange().expectStatus().isBadRequest();
    }

    private WebTestClient.ResponseSpec reserve(UUID orderId, Map<UUID, Integer> lines) {
        return client.post().uri("/api/v1/inventory/reservations").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("orderId", orderId, "lines",
                        lines.entrySet().stream().map(e -> Map.of("productId", e.getKey(), "quantity", e.getValue())).toList()))
                .exchange();
    }

    private WebTestClient.BodyContentSpec stock(UUID productId) {
        return client.get().uri("/api/v1/inventory/{id}", productId).exchange().expectStatus().isOk().expectBody();
    }

    private UUID productWithStock(int quantity) {
        UUID id = createProduct("INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        client.post().uri("/api/v1/inventory/{id}/restock", id).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("quantity", quantity))
                .exchange()
                .expectStatus().isOk();
        return id;
    }

    private UUID createProduct(String sku) {
        return client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("sku", sku, "name", "Product " + sku, "category", "inventory-test",
                        "price", Map.of("amount", "10.00", "currency", "EUR")))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ProductResponse.class).returnResult().getResponseBody().id();
    }
}
