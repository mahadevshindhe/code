package com.example.gateway.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.reactive.server.WebTestClient;

/** F2: the signing keys were never fetched, so no token can be verified. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "JWKS_URI=http://localhost:1/certs")
class IdentityProviderOutageTest {

    @LocalServerPort
    int port;

    @Test
    void anUnverifiableTokenIsNeverAccepted() {
        WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build()
                .get().uri("/api/v1/customers/me")
                .headers(headers -> headers.setBearerAuth(TestTokens.token(TestTokens.ALICE, "customer"))).exchange()
                .expectStatus().isEqualTo(503);
    }
}
