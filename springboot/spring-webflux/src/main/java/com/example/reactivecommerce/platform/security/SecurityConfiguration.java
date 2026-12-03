package com.example.reactivecommerce.platform.security;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import com.example.reactivecommerce.platform.error.GlobalErrorWebExceptionHandler;
import com.example.reactivecommerce.platform.web.CorrelationId;

/**
 * Stateless JWT resource server. The URL rules are the coarse first gate, kept in one place so
 * they can be reviewed at a glance. Ownership rules ("only your own customer record") need the
 * request's data and live on the handler method as {@code @PreAuthorize}.
 *
 * <p>Rules are evaluated top to bottom and the first match wins, so specific rules come first.
 * The final {@code anyExchange().authenticated()} makes new endpoints secure by default.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
@EnableReactiveMethodSecurity
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfiguration {

    private static final String ADMIN = Role.ADMIN.name();
    private static final String CUSTOMER = Role.CUSTOMER.name();

    @Bean
    SecurityWebFilterChain apiSecurity(ServerHttpSecurity http, GlobalErrorWebExceptionHandler errors) {
        ServerAuthenticationEntryPoint unauthorized = (exchange, ex) -> {
            // RFC 6750: tell the client which scheme to use, and whether its token was the problem
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE,
                    ex instanceof InvalidBearerTokenException ? "Bearer error=\"invalid_token\"" : "Bearer");
            return errors.handle(exchange, ex);
        };
        ServerAccessDeniedHandler forbidden = errors::handle;

        return http
                // No cookies and no sessions: the token arrives in the Authorization header on every request,
                // so CSRF (which abuses ambient cookie credentials) does not apply
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
                .cors(cors -> { })
                .authorizeExchange(rules -> rules
                        .pathMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .pathMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/webjars/**").permitAll()
                        .pathMatchers(POST, "/api/v1/auth/token", "/api/v1/auth/signup").permitAll()
                        // Public storefront: browsing the catalog, reviews and live feeds
                        .pathMatchers(GET, "/api/v1/products", "/api/v1/products/**", "/api/v1/reviews/live", "/ws/prices").permitAll()
                        .pathMatchers(POST, "/api/v1/products/*/reviews").hasRole(CUSTOMER)
                        .pathMatchers(POST, "/api/v1/orders").hasRole(CUSTOMER)
                        // Back office
                        .pathMatchers("/api/v1/products/**", "/api/v1/products", "/api/v1/inventory/**").hasRole(ADMIN)
                        .pathMatchers(POST, "/api/v1/customers").hasRole(ADMIN)
                        .pathMatchers(GET, "/api/v1/customers", "/api/v1/customers/export").hasRole(ADMIN)
                        .pathMatchers(DELETE, "/api/v1/customers/**").hasRole(ADMIN)
                        .pathMatchers("/actuator/**", "/lab/**").hasRole(ADMIN)
                        // GET/PUT /customers/{id}: authenticated here, ownership checked by @PreAuthorize
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .build();
    }

    /** Maps the {@code roles} claim to ROLE_ authorities, and uses the account id ({@code sub}) as the principal name. */
    static ReactiveJwtAuthenticationConverterAdapter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(JwtTokenIssuer.ROLES_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }

    /** {@code {bcrypt}...} today; the prefix lets the algorithm be upgraded later without invalidating stored hashes. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Explicit allow-list from configuration. Never {@code *} together with credentials. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(AuthProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.corsAllowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, CorrelationId.HEADER));
        cors.setExposedHeaders(List.of(HttpHeaders.LOCATION, CorrelationId.HEADER));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
