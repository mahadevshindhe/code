package com.example.gateway.customer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void returnsACustomerAndTheCorrelationId() {
        assertThat(mvc.get().uri("/customers/c-1").header("X-Correlation-Id", "demo-12345678"))
                .hasStatusOk()
                .hasHeader("X-Correlation-Id", "demo-12345678")
                .bodyJson().extractingPath("$.name").isEqualTo("Asha Rao");
    }

    @Test
    void unknownCustomerIsAProblem() {
        assertThat(mvc.get().uri("/customers/c-99"))
                .hasStatus(404)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }
}
