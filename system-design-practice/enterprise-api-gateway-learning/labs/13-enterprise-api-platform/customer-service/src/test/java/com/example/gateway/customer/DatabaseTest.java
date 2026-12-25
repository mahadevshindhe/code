package com.example.gateway.customer;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/** Starts PostgreSQL in Docker, because the SQL is specific to it. Skipped when Docker is not available. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
abstract class DatabaseTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");

    /** Signing keys and all other HTTP dependencies. */
    static final WireMockServer stubs = new WireMockServer(options().dynamicPort().containerThreads(100));

    @Autowired
    MockMvcTester mvc;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        stubs.start();
        registry.add("JWKS_URI", () -> stubs.baseUrl() + "/certs");
        registry.add("ORDER_SERVICE_URL", stubs::baseUrl);
        registry.add("PROVIDER_URL", stubs::baseUrl);
    }

    @BeforeEach
    void serveKeys() {
        stubs.resetAll();
        TestTokens.serveKeys(stubs);
    }

    static String bearer(String subject, String role) {
        return "Bearer " + TestTokens.token(subject, role);
    }
}
