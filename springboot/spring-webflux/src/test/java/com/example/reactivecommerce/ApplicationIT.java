package com.example.reactivecommerce;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.reactivecommerce.platform.web.CorrelationId;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

/**
 * Stage 2 gate: the application starts against real infrastructure, its probes report UP, and
 * cross-cutting behaviour (correlation ID, ProblemDetail errors, Resilience4j autoconfiguration)
 * works through the full Netty + DispatcherHandler stack.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ApplicationIT {

    @Autowired
    WebTestClient client;

    @Autowired
    JwtTokenIssuer tokens;

    @BeforeEach
    void authenticateAsAdmin() {
        client = client.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();
    }

    @Autowired
    CircuitBreakerRegistry circuitBreakers;

    @Test
    void apiDocsDescribeTheFunctionalCatalogRoutes() {
        client.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.paths['/api/v1/products'].get.operationId").isEqualTo("listProducts")
                .jsonPath("$.paths['/api/v1/products'].post.requestBody").exists()
                .jsonPath("$.paths['/api/v1/products/{id}'].get.operationId").isEqualTo("getProduct")
                .jsonPath("$.paths['/api/v1/products/{id}'].delete").exists()
                .jsonPath("$.paths['/api/v1/products/{id}/price'].put").exists()
                .jsonPath("$.paths['/api/v1/products/import'].post").exists()
                .jsonPath("$.paths['/api/v1/products/price-changes'].get").exists()
                .jsonPath("$.paths['/api/v1/orders'].post").exists(); // annotated controllers still there
    }

    @Test
    void healthIsUpWithAllDataStores() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.r2dbc.status").isEqualTo("UP")
                .jsonPath("$.components.mongo.status").isEqualTo("UP")
                .jsonPath("$.components.redis.status").isEqualTo("UP");
    }

    @Test
    void livenessIgnoresDependenciesAndReadinessIncludesThem() {
        client.get().uri("/actuator/health/liveness").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.r2dbc").doesNotExist();
        client.get().uri("/actuator/health/readiness").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.r2dbc.status").isEqualTo("UP")
                .jsonPath("$.components.mongo.status").isEqualTo("UP")
                .jsonPath("$.components.redis.status").isEqualTo("UP");
    }

    @Test
    void prometheusScrapeEndpointIsExposed() {
        client.get().uri("/actuator/prometheus").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).value(body -> assertThat(body).contains("jvm_memory_used_bytes"));
    }

    @Test
    void correlationIdIsEchoed() {
        client.get().uri("/actuator/health").header(CorrelationId.HEADER, "it-correlation-1").exchange()
                .expectHeader().valueEquals(CorrelationId.HEADER, "it-correlation-1");
    }

    @Test
    void unknownPathReturnsProblemDetail() {
        client.get().uri("/does-not-exist").header(CorrelationId.HEADER, "it-404").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("RESOURCE_NOT_FOUND")
                .jsonPath("$.correlationId").isEqualTo("it-404")
                .jsonPath("$.instance").isEqualTo("/does-not-exist");
    }

    @Test
    void malformedJsonReturnsProblemDetail() {
        client.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).bodyValue("{not json").exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errorCode").isEqualTo("BAD_REQUEST")
                .jsonPath("$.correlationId").exists();
    }

    @Test
    void resilience4jBindsConfigurationOnSpringBoot42() {
        var config = circuitBreakers.circuitBreaker("paymentGateway").getCircuitBreakerConfig();
        assertThat(config.getSlidingWindowSize()).isEqualTo(20);
        assertThat(config.getFailureRateThreshold()).isEqualTo(50f);
        assertThat(config.getMaxWaitDurationInHalfOpenState()).isEqualTo(Duration.ZERO);
    }

    @Test
    void blockHoundIsActiveInTheIntegrationJvm() {
        // Canary: proves the zero-violation IT run means something
        reactor.test.StepVerifier.create(reactor.core.publisher.Mono.fromCallable(() -> {
                            Thread.sleep(1);
                            return "slept";
                        })
                        .subscribeOn(reactor.core.scheduler.Schedulers.parallel()))
                .expectError(reactor.blockhound.BlockingOperationError.class)
                .verify(java.time.Duration.ofSeconds(5));
    }
}
