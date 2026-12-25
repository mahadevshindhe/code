package com.example.gateway.customer;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerSecurityTest {

    static final WireMockServer keys = new WireMockServer(options().dynamicPort());

    @Autowired
    MockMvcTester mvc;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        keys.start();
        TestTokens.serveKeys(keys);
        registry.add("JWKS_URI", () -> keys.baseUrl() + "/certs");
    }

    @AfterAll
    static void stop() {
        keys.stop();
    }

    @Test
    void publicInfoIsOpenButCustomersAreNot() {
        assertThat(mvc.get().uri("/public/info")).hasStatusOk();
        assertThat(mvc.get().uri("/customers/me")).hasStatus(401);
    }

    @Test
    void aCustomerSeesOnlyTheOwnRecord() {
        assertThat(get("/customers/me", TestTokens.ALICE, "customer")).hasStatusOk()
                .bodyJson().extractingPath("$.id").isEqualTo("c-1");
        assertThat(get("/customers/c-1", TestTokens.ALICE, "customer")).hasStatusOk();
        assertThat(get("/customers/c-2", TestTokens.ALICE, "customer")).hasStatus(404);
    }

    @Test
    void adminsSeeEveryRecord() {
        assertThat(get("/customers", TestTokens.CAROL, "admin")).hasStatusOk();
        assertThat(get("/customers/c-2", TestTokens.CAROL, "admin")).hasStatusOk();
        assertThat(get("/customers", TestTokens.ALICE, "customer")).hasStatus(403);
    }

    private MvcTestResult get(String path, String subject, String role) {
        return mvc.get().uri(path).header("Authorization", "Bearer " + TestTokens.token(subject, role)).exchange();
    }
}
