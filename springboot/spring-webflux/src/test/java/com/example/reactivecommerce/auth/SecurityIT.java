package com.example.reactivecommerce.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.reactivecommerce.TestAuth;
import com.example.reactivecommerce.TestcontainersConfiguration;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Authentication and authorization end to end, with real signed tokens and an anonymous client by default. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class SecurityIT {

    @Autowired
    WebTestClient client;

    @Autowired
    JwtTokenIssuer tokens;

    @Test
    void anonymousRequestToAProtectedEndpointIs401ProblemWithBearerChallenge() {
        client.get().uri("/api/v1/customers").header("X-Correlation-Id", "sec-401").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("AUTHENTICATION_REQUIRED")
                .jsonPath("$.correlationId").isEqualTo("sec-401");
    }

    @Test
    void tamperedTokenIsRejectedAsInvalid() {
        String token = TestAuth.customer(tokens, UUID.randomUUID());
        String[] parts = token.split("\\.");
        // Swap the payload for one claiming ADMIN; the signature no longer matches
        String forged = parts[0] + "." + java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"x\",\"roles\":[\"ADMIN\"],\"iss\":\"reactive-commerce\"}".getBytes()) + "." + parts[2];

        client.get().uri("/api/v1/inventory/low-stock").header(HttpHeaders.AUTHORIZATION, forged).exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
    }

    @Test
    void customerCannotUseBackOfficeEndpoints() {
        client.get().uri("/api/v1/inventory/low-stock")
                .header(HttpHeaders.AUTHORIZATION, TestAuth.customer(tokens, UUID.randomUUID())).exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.errorCode").isEqualTo("ACCESS_DENIED");
    }

    @Test
    void storefrontAndHealthArePublicButMetricsAreNot() {
        client.get().uri("/api/v1/products").exchange().expectStatus().isOk();
        client.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
        client.get().uri("/actuator/prometheus").exchange().expectStatus().isUnauthorized();
        client.get().uri("/actuator/prometheus")
                .header(HttpHeaders.AUTHORIZATION, TestAuth.customer(tokens, UUID.randomUUID())).exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void signupLoginAndObjectLevelAuthorization() {
        String email = "Shopper-" + UUID.randomUUID().toString().substring(0, 8) + "@Example.com";
        String password = "correct horse battery";
        Map<?, ?> signup = signup(email, password).expectStatus().isCreated()
                .expectHeader().cacheControl(org.springframework.http.CacheControl.noStore())
                .expectBody(Map.class).returnResult().getResponseBody();
        String customerId = signup.get("customerId").toString();

        // Usernames are case-insensitive
        String token = client.post().uri("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", email.toUpperCase(), "password", password)).exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody().get("accessToken").toString();

        client.get().uri("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.roles[0]").isEqualTo("CUSTOMER")
                .jsonPath("$.customerId").isEqualTo(customerId);

        client.get().uri("/api/v1/customers/{id}", customerId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.email").isEqualTo(email.toLowerCase());

        // Another customer's record: same endpoint, different id (IDOR)
        String other = signup("other-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com", password)
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("customerId").toString();
        client.get().uri("/api/v1/customers/{id}", other).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange()
                .expectStatus().isForbidden();
        client.put().uri("/api/v1/customers/{id}", other).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("version", 0, "fullName", "Hijacked")).exchange()
                .expectStatus().isForbidden();

        signup(email, password).expectStatus().isEqualTo(409);
    }

    @Test
    void wrongPasswordAndUnknownUserAreIndistinguishable() {
        String email = "victim-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        signup(email, "a perfectly good password").expectStatus().isCreated();

        String wrongPassword = login(email, "not the password!!");
        String unknownUser = login("nobody-" + UUID.randomUUID() + "@example.com", "not the password!!");
        assertThat(wrongPassword).isEqualTo(unknownUser).isEqualTo("Invalid username or password");
    }

    @Test
    void weakPasswordIsRejectedWithAFieldError() {
        signup("weak-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com", "short")
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("password");
    }

    private WebTestClient.ResponseSpec signup(String email, String password) {
        return client.post().uri("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("email", email, "fullName", "Test Shopper", "password", password))
                .exchange();
    }

    private String login(String username, String password) {
        return client.post().uri("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", username, "password", password)).exchange()
                .expectStatus().isUnauthorized()
                .expectBody(Map.class).returnResult().getResponseBody().get("detail").toString();
    }

    @Test
    void repeatedLoginFailuresAreRateLimitedEvenForTheRightPassword() {
        String email = "brute-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String password = "the real password!";
        signup(email, password).expectStatus().isCreated();

        for (int i = 0; i < 5; i++) {
            login(email, "guess number " + i + "!!");
        }
        client.post().uri("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", email.toUpperCase(), "password", password)).exchange() // case variants share a counter
                .expectStatus().isEqualTo(429)
                .expectHeader().value(HttpHeaders.RETRY_AFTER, v -> assertThat(Integer.parseInt(v)).isBetween(1, 60))
                .expectBody().jsonPath("$.errorCode").isEqualTo("RATE_LIMITED");
    }

    @Test
    void concurrentSignupsForOneEmailCreateExactlyOneAccount() {
        String email = "race-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        List<Integer> statuses = Flux.range(0, 8)
                .flatMap(i -> Mono.fromCallable(() -> signup(i % 2 == 0 ? email : email.toUpperCase(), "a racing password!")
                                .returnResult(Void.class).getStatus().value())
                        .subscribeOn(Schedulers.boundedElastic()), 8)
                .collectList()
                .block(Duration.ofSeconds(60));

        // Case variants race too: the unique index is on the normalized email
        assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(7);
    }
}
