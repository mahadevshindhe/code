package com.example.gateway.customer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/** Validates the token a second time: being on the internal network is not proof of identity. */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        JwtAuthenticationConverter roles = new JwtAuthenticationConverter();
        roles.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        return http
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers("/public/**", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/customers").hasRole("admin")
                        .requestMatchers(HttpMethod.DELETE, "/customers/*").hasRole("admin")
                        .requestMatchers(HttpMethod.GET, "/customers/*").hasAnyRole("customer", "admin")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(roles)))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .build();
    }
}
