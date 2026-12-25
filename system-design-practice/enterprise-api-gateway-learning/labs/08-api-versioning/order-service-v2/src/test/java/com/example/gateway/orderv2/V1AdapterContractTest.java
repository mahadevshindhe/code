package com.example.gateway.orderv2;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/** The same expectations as V1ContractTest in order-service-v1. Both must stay identical. */
@SpringBootTest
@AutoConfigureMockMvc
class V1AdapterContractTest {

    static final String PATH = "/v1/orders";

    @Autowired
    MockMvcTester mvc;

    @Test
    void returnsExactlyTheV1Fields() {
        assertThat(mvc.get().uri(PATH + "/1001")).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"id\":\"1001\",\"customerName\":\"Asha Rao\",\"total\":\"42.50\"}");
    }

    @Test
    void createsAnOrderFromTheV1Model() {
        assertThat(post("{\"customerName\":\"Ben Okoro\",\"total\":\"9.99\"}")).hasStatus(201).bodyJson()
                .isLenientlyEqualTo("{\"customerName\":\"Ben Okoro\",\"total\":\"9.99\"}");
    }

    @Test
    void rejectsTheV2Model() {
        assertThat(post("{\"customer\":{\"givenName\":\"Ben\",\"familyName\":\"Okoro\"},"
                + "\"total\":{\"amount\":\"9.99\",\"currency\":\"GBP\"}}")).hasStatus(400);
    }

    @Test
    void unknownOrderIs404() {
        assertThat(mvc.get().uri(PATH + "/9999")).hasStatus(404);
    }

    private MockMvcTester.MockMvcRequestBuilder post(String body) {
        return mvc.post().uri(PATH).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
