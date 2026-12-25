package com.example.gateway.order;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void createdOrderCanBeReadThroughItsLocation() {
        MvcTestResult created = mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":\"c-1\",\"amount\":\"42.50\",\"currency\":\"GBP\"}").exchange();

        assertThat(created).hasStatus(201);
        assertThat(mvc.get().uri(created.getResponse().getHeader("Location"))).hasStatusOk()
                .bodyJson().extractingPath("$.total.amount").isEqualTo("42.50");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"customerId\":\"c-1\",\"amount\":\"-1\",\"currency\":\"GBP\"}",
            "{\"customerId\":\"c-1\",\"amount\":\"1.00\",\"currency\":\"pounds\"}",
            "not json"})
    void invalidBodyIsAProblem(String body) {
        assertThat(mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .hasStatus(400)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void exportIsNotTreatedAsAnOrderId() {
        assertThat(mvc.get().uri("/orders/export")).hasStatusOk().bodyText().startsWith("id,customerId");
    }
}
