package com.example.gateway.orderv2;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class V2ContractTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void returnsExactlyTheV2Fields() {
        assertThat(mvc.get().uri("/orders/1001")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id":"1001","customer":{"givenName":"Asha","familyName":"Rao"},
                 "total":{"amount":"42.50","currency":"GBP"},"lines":[]}""");
    }

    @Test
    void rejectsTheV1Model() {
        assertThat(mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerName\":\"Ben Okoro\",\"total\":\"9.99\"}")).hasStatus(400);
    }
}
