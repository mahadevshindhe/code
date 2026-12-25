package com.example.gateway.gateway;

import java.time.Instant;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewaySecurityTest {

    static final WireMockServer upstream = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    WebTestClient client;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        upstream.start();
        registry.add("CUSTOMER_SERVICE_URL", upstream::baseUrl);
        registry.add("JWKS_URI", () -> upstream.baseUrl() + "/certs");
    }

    @AfterAll
    static void stop() {
        upstream.stop();
    }

    @BeforeEach
    void setUp() {
        upstream.resetAll();
        TestTokens.serveKeys(upstream);
        upstream.stubFor(any(urlPathMatching("/(customers|public).*")).willReturn(okJson("{}")));
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void publicEndpointNeedsNoToken() {
        client.get().uri("/api/v1/public/info").exchange().expectStatus().isOk();
    }

    @Test
    void customerReadsTheOwnProfileAndTheTokenIsRelayed() {
        String token = TestTokens.token(TestTokens.ALICE, "customer");
        call("/api/v1/customers/me", token).expectStatus().isOk();
        upstream.verify(getRequestedFor(urlEqualTo("/customers/me"))
                .withHeader("Authorization", equalTo("Bearer " + token)));
    }

    @Test
    void onlyAdminsListAndDelete() {
        call("/api/v1/customers", TestTokens.token(TestTokens.CAROL, "admin")).expectStatus().isOk();
        call("/api/v1/customers", TestTokens.token(TestTokens.ALICE, "customer"))
                .expectStatus().isForbidden()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
        client.delete().uri("/api/v1/customers/c-2")
                .headers(headers -> headers.setBearerAuth(TestTokens.token(TestTokens.ALICE, "customer"))).exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void missingTokenIs401WithAChallenge() {
        client.get().uri("/api/v1/customers/me").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void invalidTokensAre401() {
        String valid = TestTokens.token(TestTokens.ALICE, "customer");
        int signature = valid.lastIndexOf('.') + 1;
        String altered = valid.substring(0, signature)
                + (valid.charAt(signature) == 'A' ? 'B' : 'A') + valid.substring(signature + 1);
        expectInvalid(altered);
        // Beyond the 60 seconds of clock skew that Spring Security tolerates.
        expectInvalid(TestTokens.token(TestTokens.ALICE, "meridian-api", Instant.now().minusSeconds(120), "customer"));
        expectInvalid(TestTokens.token(TestTokens.ALICE, "another-api", Instant.now().plusSeconds(300), "customer"));
        expectInvalid("not-a-jwt");
    }

    @Test
    void pathsWithoutARuleAreDenied() {
        call("/api/v1/unknown", TestTokens.token(TestTokens.CAROL, "admin")).expectStatus().isForbidden();
    }

    private void expectInvalid(String token) {
        call("/api/v1/customers/me", token)
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
    }

    private WebTestClient.ResponseSpec call(String path, String token) {
        return client.get().uri(path).headers(headers -> headers.setBearerAuth(token)).exchange();
    }
}
