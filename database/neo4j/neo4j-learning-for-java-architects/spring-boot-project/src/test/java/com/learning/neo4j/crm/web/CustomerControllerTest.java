package com.learning.neo4j.crm.web;

import com.learning.neo4j.crm.dto.CustomerDtos.CustomerResponse;
import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.service.CustomerGraphService;
import com.learning.neo4j.crm.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web slice: controller + JSON + validation + exception mapping, services mocked. */
@WebMvcTest(CustomerController.class)
class CustomerControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerService customerService;

    @MockitoBean
    CustomerGraphService graphService;

    @Test
    void createReturns201WithLocation() throws Exception {
        when(customerService.create(any())).thenReturn(new CustomerResponse("c9", "Zoe", "zoe@example.com", null));

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Zoe", "email": "zoe@example.com"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/customers/c9"))
                .andExpect(jsonPath("$.id").value("c9"));
    }

    @Test
    void invalidEmailReturns400() throws Exception {
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Zoe", "email": "not-an-email"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownCustomerReturns404ProblemDetail() throws Exception {
        when(customerService.get("x")).thenThrow(new NotFoundException("Customer", "x"));

        mvc.perform(get("/api/customers/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Customer not found: x"));
    }

    @Test
    void recommendationLimitIsValidated() throws Exception {
        mvc.perform(get("/api/customers/c1/recommendations").param("limit", "500"))
                .andExpect(status().isBadRequest());
    }
}
