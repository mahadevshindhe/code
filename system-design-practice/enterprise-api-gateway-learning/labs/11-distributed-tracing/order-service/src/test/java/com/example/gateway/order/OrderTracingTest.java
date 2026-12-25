package com.example.gateway.order;

import java.util.List;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/** With parallel calls, because that is where the context is lost most easily. */
@AutoConfigureTracing
@AutoConfigureMockMvc
@SpringBootTest(properties = {"PARALLEL_CALLS=true", "management.tracing.export.otlp.enabled=false"})
class OrderTracingTest {

    static final String TRACE = "4bf92f3577b34da6a3ce929d0e0e4736";
    static final WireMockServer dependencies = new WireMockServer(options().dynamicPort());

    @Autowired
    MockMvcTester mvc;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        dependencies.start();
        registry.add("INVENTORY_URL", dependencies::baseUrl);
        registry.add("PAYMENT_URL", dependencies::baseUrl);
    }

    @AfterAll
    static void stop() {
        dependencies.stop();
    }

    @BeforeEach
    void setUp() {
        dependencies.resetAll();
        dependencies.stubFor(any(anyUrl()).willReturn(ok()));
    }

    @Test
    void everyCallCarriesTheSameTraceAndCorrelationId() {
        assertThat(createOrder()).hasStatus(201);

        List<LoggedRequest> calls = dependencies.findAll(anyRequestedFor(anyUrl()));
        assertThat(calls).extracting(LoggedRequest::getUrl)
                .containsExactlyInAnyOrder("/stock", "/shipping-estimate", "/payments");
        assertThat(calls).allSatisfy(call -> {
            assertThat(call.getHeader("traceparent")).startsWith("00-" + TRACE);
            assertThat(call.getHeader("X-Correlation-Id")).isEqualTo("demo-12345678");
        });
    }

    @Test
    void aFailedPaymentDoesNotCreateAnOrder() {
        dependencies.stubFor(post("/payments").willReturn(serverError()));
        assertThat(createOrder()).hasStatus(502).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    private MockMvcTester.MockMvcRequestBuilder createOrder() {
        return mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .header("traceparent", "00-" + TRACE + "-00f067aa0ba902b7-01")
                .header("X-Correlation-Id", "demo-12345678")
                .content("{\"customerId\":\"c-1\",\"amount\":\"42.50\",\"currency\":\"GBP\"}");
    }
}
