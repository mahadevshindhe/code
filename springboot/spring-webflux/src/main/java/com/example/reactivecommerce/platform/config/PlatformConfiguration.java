package com.example.reactivecommerce.platform.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;

@Configuration(proxyBeanMethods = false)
public class PlatformConfiguration {

    /**
     * All "now" values come from here, so tests can use a fixed clock. It ticks in microseconds
     * because PostgreSQL {@code timestamptz} stores microseconds. A finer clock would make the
     * timestamp returned by a POST differ from the one a later GET reads back.
     */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    @Bean
    OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("Reactive Commerce Platform API")
                .version("v1")
                .description("Spring WebFlux reference architecture. Errors use RFC 9457 application/problem+json."))
                // "Authorize" button in Swagger UI: paste a token from POST /api/v1/auth/token
                .components(new Components().addSecuritySchemes("bearer-jwt",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}
