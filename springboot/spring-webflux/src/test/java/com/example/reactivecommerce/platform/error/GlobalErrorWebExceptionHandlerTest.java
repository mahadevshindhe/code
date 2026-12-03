package com.example.reactivecommerce.platform.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.HandlerStrategies;
import org.springframework.web.reactive.function.server.RouterFunctions;

import com.example.reactivecommerce.platform.web.CorrelationId;
import com.example.reactivecommerce.platform.web.CorrelationIdWebFilter;

import io.micrometer.tracing.Tracer;
import reactor.core.publisher.Mono;

/** Every failure category maps to the same RFC 9457 shape with a stable errorCode. */
class GlobalErrorWebExceptionHandlerTest {

    private final GlobalErrorWebExceptionHandler handler = new GlobalErrorWebExceptionHandler(
            ServerCodecConfigurer.create(), new DefaultListableBeanFactory().getBeanProvider(Tracer.class));

    private final WebTestClient client = WebTestClient
            .bindToRouterFunction(RouterFunctions.route()
                    .GET("/not-found", _ -> Mono.error(new ResourceNotFoundException("Order", "o-1")))
                    .GET("/rule", _ -> Mono.error(new BusinessRuleException("Order total exceeds credit limit")))
                    .GET("/duplicate", _ -> Mono.error(new DataIntegrityViolationException("duplicate key value violates unique constraint \"customers_email_key\"")))
                    .GET("/db-down", _ -> Mono.error(new QueryTimeoutException("connection reset")))
                    .GET("/timeout", _ -> Mono.error(new TimeoutException("Did not observe any item within 2000ms")))
                    .GET("/partner", _ -> Mono.error(new ExternalServiceException("payment-gateway", "HTTP 502", null)))
                    .GET("/bug", _ -> Mono.error(new IllegalStateException("secret internal detail: password=hunter2")))
                    .build())
            .handlerStrategies(HandlerStrategies.builder().exceptionHandler(handler).build())
            .webFilter(new CorrelationIdWebFilter())
            .build();

    @Test
    void resourceNotFound() {
        expectProblem("/not-found", 404, "RESOURCE_NOT_FOUND")
                .jsonPath("$.detail").isEqualTo("Order 'o-1' was not found")
                .jsonPath("$.instance").isEqualTo("/not-found")
                .jsonPath("$.type").isEqualTo("urn:reactive-commerce:error:resource-not-found");
    }

    @Test
    void businessRuleViolation() {
        expectProblem("/rule", 422, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void integrityViolationBecomesConflictWithoutLeakingSql() {
        expectProblem("/duplicate", 409, "CONFLICT")
                .jsonPath("$.detail").value(String.class, detail -> assertThat(detail).doesNotContain("customers_email_key"));
    }

    @Test
    void transientDatabaseFailure() {
        expectProblem("/db-down", 503, "DATABASE_UNAVAILABLE");
    }

    @Test
    void reactorTimeout() {
        expectProblem("/timeout", 504, "UPSTREAM_TIMEOUT");
    }

    @Test
    void externalService() {
        expectProblem("/partner", 503, "EXTERNAL_SERVICE_UNAVAILABLE");
    }

    @Test
    void unexpectedErrorDoesNotLeakMessage() {
        expectProblem("/bug", 500, "INTERNAL_ERROR")
                .jsonPath("$.detail").isEqualTo("An unexpected error occurred");
    }

    // Framework errors (unknown route, malformed JSON) are covered in ApplicationIT. A bare
    // RouterFunction bound as the HttpHandler writes those statuses without consulting
    // WebExceptionHandlers; the real app goes through DispatcherHandler, which does.

    private WebTestClient.BodyContentSpec expectProblem(String path, int status, String errorCode) {
        return client.get().uri(path).header(CorrelationId.HEADER, "test-123")
                .exchange()
                .expectStatus().isEqualTo(status)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(status)
                .jsonPath("$.errorCode").isEqualTo(errorCode)
                .jsonPath("$.correlationId").isEqualTo("test-123");
    }
}
