package com.example.gateway.basics;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity.CsrfSpec;
import org.springframework.security.core.userdetails.MapReactiveUserDetailsService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityFilterChain(ServerHttpSecurity http) {
        return http
            .httpBasic(Customizer.withDefaults())
            .csrf(CsrfSpec::disable)
            .authorizeExchange(exchanges -> exchanges
                .pathMatchers("/anything/**").authenticated()
                .anyExchange().permitAll())
            .build();
    }

    // Not {noop}: Spring Security re-hashes such passwords at full BCrypt cost, which is slow enough per
    // request to hide the rate limiter.
    // shortcut: minimum BCrypt strength, use the default (10) or higher for real passwords
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(4);
    }

    // shortcut: hard-coded demo user, replace with a real identity provider outside this lab
    @Bean
    MapReactiveUserDetailsService users(PasswordEncoder encoder) {
        return new MapReactiveUserDetailsService(
                User.withUsername("user").password(encoder.encode("password")).roles("USER").build());
    }

}
