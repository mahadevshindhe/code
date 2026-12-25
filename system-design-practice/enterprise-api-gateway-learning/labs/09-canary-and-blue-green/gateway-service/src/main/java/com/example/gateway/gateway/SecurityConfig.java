package com.example.gateway.gateway;

import org.springframework.boot.security.autoconfigure.actuate.web.reactive.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/** Only the weight endpoint is protected here; Lab 02 covers authentication of API clients. */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        return http
                .authorizeExchange(rules -> rules
                        .matchers(EndpointRequest.to(CanaryEndpoint.class)).hasRole("RELEASE_MANAGER")
                        .anyExchange().permitAll())
                .httpBasic(Customizer.withDefaults())
                // Called by a script with explicit credentials, not by a browser session.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .build();
    }
}
