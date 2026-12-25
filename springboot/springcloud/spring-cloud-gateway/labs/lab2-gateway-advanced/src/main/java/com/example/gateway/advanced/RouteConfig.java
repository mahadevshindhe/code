package com.example.gateway.advanced;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;

import reactor.core.publisher.Mono;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * Java DSL routes. Each one adds an X-TestHeader so a response shows which route served it.
 * The default-filters in application.yml do not apply here, hence the repeated prefixPath.
 */
@Configuration(proxyBeanMethods = false)
class RouteConfig {

    record Hello(String message) {
    }

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder, @Value("${httpbin.uri}") String httpbin) {
        return builder.routes()
            // Combined predicates: host AND path
            .route("host_and_path", r -> r.host("**.abc.org").and().path("/anything/png")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "foobar"))
                .uri(httpbin))
            .route("image_webp", r -> r.path("/image/webp")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-AnotherHeader", "baz"))
                .uri(httpbin))
            // Predicate on the request body
            .route("read_body_pred", r -> r.host("*.readbody.org")
                    .and().readBody(String.class, s -> s.trim().equalsIgnoreCase("hi"))
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "read_body_pred"))
                .uri(httpbin))
            // Request body: String -> JSON object
            .route("rewrite_request_obj", r -> r.host("*.rewriterequestobj.org")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "rewrite_request")
                    .modifyRequestBody(String.class, Hello.class, MediaType.APPLICATION_JSON_VALUE,
                            (exchange, s) -> Mono.just(new Hello(s.toUpperCase(Locale.ROOT)))))
                .uri(httpbin))
            // Request body: String -> String
            .route("rewrite_request_upper", r -> r.host("*.rewriterequestupper.org")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "rewrite_request_upper")
                    .modifyRequestBody(String.class, String.class,
                            (exchange, s) -> Mono.just(s.toUpperCase(Locale.ROOT).repeat(2))))
                .uri(httpbin))
            // Response body: String -> String
            .route("rewrite_response_upper", r -> r.host("*.rewriteresponseupper.org")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "rewrite_response_upper")
                    .modifyResponseBody(String.class, String.class,
                            (exchange, s) -> Mono.just(s.toUpperCase(Locale.ROOT))))
                .uri(httpbin))
            // An empty upstream body reaches the function as null
            .route("rewrite_empty_response", r -> r.host("*.rewriteemptyresponse.org")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "rewrite_empty_response")
                    .modifyResponseBody(String.class, String.class,
                            (exchange, s) -> Mono.just(s == null ? "emptybody" : s.toUpperCase(Locale.ROOT))))
                .uri(httpbin))
            // ...and may be turned into an error
            .route("rewrite_response_fail_supplier", r -> r.host("*.rewriteresponsewithfailsupplier.org")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "rewrite_response_fail_supplier")
                    .modifyResponseBody(String.class, String.class,
                            (exchange, s) -> s == null
                                    ? Mono.error(new IllegalArgumentException("upstream body was empty"))
                                    : Mono.just(s.toUpperCase(Locale.ROOT))))
                .uri(httpbin))
            // Response body: JSON object -> plain text
            .route("rewrite_response_obj", r -> r.host("*.rewriteresponseobj.org")
                .filters(f -> f.prefixPath("/httpbin")
                    .addResponseHeader("X-TestHeader", "rewrite_response_obj")
                    .modifyResponseBody(Map.class, String.class, MediaType.TEXT_PLAIN_VALUE,
                            (exchange, map) -> Mono.just(map.get("data").toString()))
                    .setResponseHeader("Content-Type", MediaType.TEXT_PLAIN_VALUE))
                .uri(httpbin))
            // Custom GatewayFilter; order -1 puts it ahead of the other routes
            .route("throttle", r -> r.order(-1).host("**.throttle.org").and().path("/get")
                .filters(f -> f.prefixPath("/httpbin")
                    .filter(new ThrottleGatewayFilter(1, 1, Duration.ofSeconds(10))))
                .uri(httpbin))
            .build();
    }

    /** Served by the gateway itself, no upstream involved. */
    @Bean
    RouterFunction<ServerResponse> localEndpoint() {
        return RouterFunctions.route().GET("/testfun", request -> ServerResponse.ok().bodyValue("hello")).build();
    }

}
