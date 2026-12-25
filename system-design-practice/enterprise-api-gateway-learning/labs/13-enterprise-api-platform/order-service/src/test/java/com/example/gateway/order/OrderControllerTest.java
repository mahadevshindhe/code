package com.example.gateway.order;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

class OrderControllerTest extends DatabaseTest {

    @Test
    void bothVersionsDescribeTheSameOrder() {
        assertThat(get("/v2/orders/1001", TestTokens.ALICE)).hasStatusOk().bodyJson().isStrictlyEqualTo(
                "{\"id\":\"1001\",\"status\":\"CONFIRMED\",\"total\":{\"value\":\"42.50\",\"currency\":\"GBP\"}}");
        assertThat(get("/v1/orders/1001", TestTokens.ALICE)).hasStatusOk().bodyJson().isStrictlyEqualTo(
                "{\"id\":\"1001\",\"status\":\"CONFIRMED\",\"total\":\"42.50\"}");
    }

    @Test
    void anotherCustomersOrderLooksMissing() {
        assertThat(get("/v2/orders/1001", TestTokens.BOB)).hasStatus(404)
                .bodyJson().extractingPath("$.correlationId").isNotNull();
        assertThat(get("/v1/orders/1001", TestTokens.BOB)).hasStatus(404);
    }

    @Test
    void createsOrders() {
        assertThat(post("{\"total\":{\"value\":\"9.9\",\"currency\":\"GBP\"}}")).hasStatus(201)
                .bodyJson().extractingPath("$.total.value").isEqualTo("9.90");
        assertThat(post("{\"total\":{\"value\":\"0\",\"currency\":\"GBP\"}}")).hasStatus(400);
        assertThat(post("{}")).hasStatus(400);
    }

    private MockMvcTester.MockMvcRequestBuilder get(String path, String subject) {
        return mvc.get().uri(path).header("Authorization", bearer(subject, "customer"));
    }

    private MockMvcTester.MockMvcRequestBuilder post(String body) {
        return mvc.post().uri("/v2/orders").header("Authorization", bearer(TestTokens.ALICE, "customer"))
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
