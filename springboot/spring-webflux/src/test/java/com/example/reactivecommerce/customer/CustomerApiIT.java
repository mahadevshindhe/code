package com.example.reactivecommerce.customer;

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
import com.example.reactivecommerce.customer.api.CustomerDtos.CustomerResponse;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Customer API end to end: Netty, the annotated controller, R2DBC and real PostgreSQL. Covers
 * what a mocked slice cannot prove: the SQL derived from method names, the DB-generated id,
 * {@code @Version} predicates, the unique constraint, and NDJSON over a real socket.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CustomerApiIT {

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
    void customerLifecycleWithOptimisticLockingAndSoftDelete() {
        String email = uniqueEmail();
        CustomerResponse created = register(email, "Ada Lovelace");
        assertThat(created.id()).isNotNull();
        assertThat(created.version()).isZero();

        // What the POST returned must equal what the database stored (microsecond-tick Clock)
        client.get().uri("/api/v1/customers/{id}", created.id()).exchange()
                .expectStatus().isOk()
                .expectBody(CustomerResponse.class)
                .value(stored -> assertThat(stored.createdAt()).isEqualTo(created.createdAt()));

        // Same address, different case: canonicalised by the domain, then rejected by the unique constraint
        client.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("email", email.toUpperCase(), "fullName", "Impostor"))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.errorCode").isEqualTo("CONFLICT");

        client.put().uri("/api/v1/customers/{id}", created.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 0, "fullName", "Ada King"))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.fullName").isEqualTo("Ada King")
                .jsonPath("$.version").isEqualTo(1);

        client.put().uri("/api/v1/customers/{id}", created.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 0, "fullName", "Stale write"))
                .exchange()
                .expectStatus().isEqualTo(409);

        client.delete().uri("/api/v1/customers/{id}", created.id()).exchange().expectStatus().isNoContent();
        client.delete().uri("/api/v1/customers/{id}", created.id()).exchange().expectStatus().isNoContent(); // idempotent

        client.get().uri("/api/v1/customers/{id}", created.id()).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("INACTIVE")
                .jsonPath("$.version").isEqualTo(2);

        client.put().uri("/api/v1/customers/{id}", created.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 2, "fullName", "Too late"))
                .exchange()
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.errorCode").isEqualTo("BUSINESS_RULE_VIOLATION");
    }

    /**
     * Two clients update the same version concurrently. Exactly one write wins. The loser fails
     * either at the explicit version check or at the {@code WHERE version = ?} predicate; both
     * become 409.
     */
    @Test
    void concurrentUpdatesOfTheSameVersionLetExactlyOneWin() {
        CustomerResponse created = register(uniqueEmail(), "Race Condition");
        WebClient http = WebClient.builder().baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();
        Mono<Integer> update = http.put().uri("/api/v1/customers/{id}", created.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("version", 0, "fullName", "Writer"))
                .exchangeToMono(response -> response.releaseBody().thenReturn(response.statusCode().value()));

        StepVerifier.create(Mono.zip(update, update).map(t -> List.of(t.getT1(), t.getT2()).stream().sorted().toList()))
                .expectNext(List.of(200, 409))
                .verifyComplete();
    }

    @Test
    void listIsPagedAndSortedWithStableEnvelope() {
        register(uniqueEmail(), "Paging One");
        register(uniqueEmail(), "Paging Two");
        register(uniqueEmail(), "Paging Three");

        client.get().uri("/api/v1/customers?status=ACTIVE&size=2&sort=email,asc").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content.length()").isEqualTo(2)
                .jsonPath("$.page").isEqualTo(0)
                .jsonPath("$.size").isEqualTo(2)
                .jsonPath("$.totalElements").value(Integer.class, total -> assertThat(total).isGreaterThanOrEqualTo(3));
    }

    @Test
    void exportStreamsAllCustomersAsNdjson() {
        register(uniqueEmail(), "Export Me");
        var rows = client.get().uri("/api/v1/customers/export").accept(MediaType.APPLICATION_NDJSON).exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_NDJSON)
                .returnResult(CustomerResponse.class)
                .getResponseBody();
        StepVerifier.create(rows.filter(c -> c.fullName().equals("Export Me")).count())
                .assertNext(n -> assertThat(n).isGreaterThanOrEqualTo(1))
                .verifyComplete();
    }

    private CustomerResponse register(String email, String fullName) {
        return client.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("email", email, "fullName", fullName))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CustomerResponse.class)
                .returnResult()
                .getResponseBody();
    }

    private static String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }
}
