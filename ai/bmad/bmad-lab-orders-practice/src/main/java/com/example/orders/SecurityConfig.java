package com.example.orders;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        // Without this, an unexpected server error would be reported as a login failure.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/orders").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/orders/*").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/actuator/metrics/**").hasRole("WAREHOUSE")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .build();
    }

    // shortcut: plain-text practice logins, replace with OAuth2 tokens before any real use (AD-7)
    @Bean
    UserDetailsService practiceUsers() {
        return new InMemoryUserDetailsManager(
                User.withUsername("asha").password("{noop}asha").roles("CUSTOMER").build(),
                User.withUsername("ben").password("{noop}ben").roles("CUSTOMER").build(),
                User.withUsername("warehouse").password("{noop}warehouse").roles("WAREHOUSE").build());
    }
}
