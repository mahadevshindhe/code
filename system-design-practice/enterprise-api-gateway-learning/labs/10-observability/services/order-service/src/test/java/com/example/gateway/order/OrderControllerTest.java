package com.example.gateway.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void findsOrders() {
        assertThat(mvc.get().uri("/orders/1001")).hasStatusOk();
        assertThat(mvc.get().uri("/orders/9999")).hasStatus(404);
    }
}
