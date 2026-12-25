package com.example.gateway.payment;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void createdPaymentCanBeReadThroughItsLocation() {
        MvcTestResult created = mvc.post().uri("/payments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":\"1001\",\"amount\":\"42.50\",\"currency\":\"GBP\"}").exchange();

        assertThat(created).hasStatus(201);
        assertThat(mvc.get().uri(created.getResponse().getHeader("Location"))).hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("CAPTURED");
    }

    @Test
    void invalidBodyIsAProblem() {
        assertThat(mvc.post().uri("/payments").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .hasStatus(400)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void unknownPaymentIs404() {
        assertThat(mvc.get().uri("/payments/p-99")).hasStatus(404);
    }
}
