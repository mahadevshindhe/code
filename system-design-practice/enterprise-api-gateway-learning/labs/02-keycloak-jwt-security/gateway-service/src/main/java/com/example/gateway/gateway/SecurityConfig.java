package com.example.gateway.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

/** Coarse rules at the edge. Ownership is decided in the service, which knows the data. */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http, ProblemWriter problems) {
        JwtAuthenticationConverter roles = new JwtAuthenticationConverter();
        roles.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        ServerAuthenticationEntryPoint unauthorized = unauthorized(problems);
        ServerAccessDeniedHandler forbidden = (exchange, denied) ->
                problems.write(exchange, HttpStatus.FORBIDDEN, "You do not have the required role.");

        return http
                .authorizeExchange(rules -> rules
                        .pathMatchers("/api/v1/public/**", "/actuator/health/**").permitAll()
                        .pathMatchers(HttpMethod.GET, "/api/v1/customers").hasRole("admin")
                        .pathMatchers(HttpMethod.DELETE, "/api/v1/customers/*").hasRole("admin")
                        .pathMatchers(HttpMethod.GET, "/api/v1/customers/*").hasAnyRole("customer", "admin")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(roles))))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                // Bearer tokens are not sent automatically by browsers, so CSRF does not apply.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .build();
    }

    /** Only the standard error code is returned; the reason for the rejection would help an attacker. */
    private static ServerAuthenticationEntryPoint unauthorized(ProblemWriter problems) {
        return (exchange, failure) -> {
            String challenge = failure instanceof OAuth2AuthenticationException oauth
                    ? "Bearer error=\"" + oauth.getError().getErrorCode() + "\"" : "Bearer";
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, challenge);
            return problems.write(exchange, HttpStatus.UNAUTHORIZED, "A valid access token is required.");
        };
    }
}
