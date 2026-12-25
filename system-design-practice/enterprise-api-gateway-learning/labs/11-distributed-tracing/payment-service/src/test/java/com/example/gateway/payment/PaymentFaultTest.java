package com.example.gateway.payment;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentFaultTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void faultsCanBeSwitchedOnAndOff() {
        String payment = "{\"orderId\":\"1001\",\"amount\":\"42.50\",\"currency\":\"GBP\"}";

        assertThat(post("/payments", payment)).hasStatus(201);
        assertThat(post("/lab/faults", "{\"errorRate\":1,\"delayMs\":0}")).hasStatusOk();
        assertThat(post("/payments", payment)).hasStatus(500);
        assertThat(post("/lab/faults", "{\"errorRate\":0,\"delayMs\":0}")).hasStatusOk();
        assertThat(post("/payments", payment)).hasStatus(201);
    }

    private MockMvcTester.MockMvcRequestBuilder post(String path, String body) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
