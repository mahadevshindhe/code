package com.example.gateway.customer;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CustomerController {

    public record Customer(String id, String name, String email) {
    }

    private final JdbcClient jdbc;

    public CustomerController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** There is no endpoint that takes a customer ID, so there is no other customer's record to protect. */
    @GetMapping("/customers/me")
    Customer me(@AuthenticationPrincipal Jwt token) {
        return jdbc.sql("select id, name, email from customer where subject = :subject")
                .param("subject", token.getSubject())
                .query(Customer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
    }
}
