package com.example.orders.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.example.orders.PostgresTestConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class ViewOrderTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;

    String ashasOrder;

    @BeforeEach
    void ashaPlacesAnOrder() throws Exception {
        db.update("update inventory_stock_item set available = 20, unit_price = 79.90 where sku = 'KEYBOARD'");
        db.update("update inventory_stock_item set available = 20, unit_price = 24.50 where sku = 'MOUSE'");
        String placed = mvc.perform(post("/orders").with(httpBasic("asha", "asha"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"lines": [{"sku": "MOUSE", "quantity": 1}, {"sku": "KEYBOARD", "quantity": 2}]}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        ashasOrder = JsonPath.read(placed, "$.id");
    }

    @Test // E01-REQ-07
    void showsACustomerTheirOwnOrder() throws Exception {
        view("asha", ashasOrder).andExpect(status().isOk()).andExpect(content().json(expectedOrder(), JsonCompareMode.STRICT));
    }

    @Test // E01-REQ-07, AD-8
    void showsTheOriginalPriceAfterAPriceChange() throws Exception {
        db.update("update inventory_stock_item set unit_price = 99.00 where sku = 'KEYBOARD'");

        view("asha", ashasOrder).andExpect(status().isOk()).andExpect(content().json(expectedOrder(), JsonCompareMode.STRICT));
    }

    @Test // E01-REQ-08
    void answersAnotherCustomerAsIfTheOrderDidNotExist() throws Exception {
        String unknown = view("asha", UUID.randomUUID().toString())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Order not found"))
                .andReturn().getResponse().getContentAsString();

        String someoneElses = view("ben", ashasOrder)
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();

        assertThat(someoneElses).isEqualTo(unknown);
    }

    @Test // E01-REQ-07
    void refusesAMalformedId() throws Exception {
        view("asha", "abc").andExpect(status().isBadRequest());
    }

    @Test // E01-REQ-07, AD-7
    void requiresACustomerLogin() throws Exception {
        mvc.perform(get("/orders/" + ashasOrder)).andExpect(status().isUnauthorized());
        view("warehouse", ashasOrder).andExpect(status().isForbidden());
    }

    private ResultActions view(String user, String id) throws Exception {
        return mvc.perform(get("/orders/" + id).with(httpBasic(user, user)));
    }

    private String expectedOrder() {
        return """
                {"id": "%s", "state": "PLACED", "total": 184.30, "lines": [
                    {"sku": "KEYBOARD", "quantity": 2, "unitPrice": 79.90},
                    {"sku": "MOUSE", "quantity": 1, "unitPrice": 24.50}]}""".formatted(ashasOrder);
    }
}
