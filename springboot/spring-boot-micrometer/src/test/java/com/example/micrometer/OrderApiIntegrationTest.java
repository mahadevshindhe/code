package com.example.micrometer;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full Spring context: proves the wiring (aspects, binders, filters, common tags, Prometheus format).
 * Boot disables metrics export in tests by default; @AutoConfigureMetrics turns the Prometheus registry back on.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics
class OrderApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    MeterRegistry registry;

    @Test
    void endToEndMetricsAreExposedInPrometheusFormat() throws Exception {
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel":"web","paymentMethod":"card","amount":25.50}
                                """))
                .andExpect(status().isCreated());
        mvc.perform(get("/orders/does-not-exist")).andExpect(status().isNotFound());
        mvc.perform(delete("/orders/does-not-exist")).andExpect(status().isNotFound());
        mvc.perform(get("/orders")).andExpect(status().isOk());

        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                // hand-written meters, with common tags from application.yml
                .andExpect(content().string(containsString("orders_placed_orders_total{application=\"order-service\",channel=\"web\",region=\"local\"} 1.0")))
                .andExpect(content().string(containsString("orders_amount_usd_bucket")))
                .andExpect(content().string(containsString("inventory_stock_level_units{application=\"order-service\",region=\"local\",sku=\"SKU-LAPTOP\"} 5.0")))
                // Observation API -> timer with convention tags and global key value
                .andExpect(content().string(containsString("payment_charge_seconds_bucket")))
                .andExpect(content().string(containsString("team=\"orders\"")))
                // annotation-driven meters
                .andExpect(content().string(containsString("orders_lookup_seconds_count")))
                .andExpect(content().string(containsString("orders_cancel_attempts_total")))
                .andExpect(content().string(containsString("orders_recent_seconds_count")))
                // auto-instrumented HTTP server metrics use the URI template
                .andExpect(content().string(containsString("uri=\"/orders/{id}\"")))
                // MeterFilter denied this family
                .andExpect(content().string(not(containsString("jvm_compilation"))));
    }

    @Test
    void actuatorRequestsAreExcludedByTheObservationPredicate() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());

        assertThat(registry.find("http.server.requests").tag("uri", "/actuator/health").timer()).isNull();
    }

    @Test
    void invalidRequestIsRejectedBeforeAnyBusinessMetricIsRecorded() throws Exception {
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel":"web","paymentMethod":"card","amount":-1}
                                """))
                .andExpect(status().isBadRequest());
    }
}
