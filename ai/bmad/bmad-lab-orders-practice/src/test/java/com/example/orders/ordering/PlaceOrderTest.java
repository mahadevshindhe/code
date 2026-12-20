package com.example.orders.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.example.orders.PostgresTestConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class PlaceOrderTest {

    static final String TWO_KEYBOARDS = """
            {"lines": [{"sku": "KEYBOARD", "quantity": 2}]}""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired MeterRegistry metrics;
    @Autowired MetricsProperties metricsProperties;

    @BeforeEach
    void resetStock() {
        db.execute("truncate ordering_order, ordering_order_line, ordering_order_history, "
                + "inventory_reservation, inventory_reservation_line");
        db.update("update inventory_stock_item set available = 5, unit_price = 79.90 where sku = 'KEYBOARD'");
        db.update("update inventory_stock_item set available = 1 where sku = 'MONITOR'");
        db.update("update inventory_stock_item set available = 20 where sku = 'MOUSE'");
    }

    @Test // E01-REQ-01, E01-REQ-02
    void placesAnOrderAndHoldsItsStock() throws Exception {
        place("asha", TWO_KEYBOARDS)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("PLACED"))
                .andExpect(jsonPath("$.total").value(159.80));

        assertThat(available("KEYBOARD")).isEqualTo(3);
        assertThat(db.queryForObject("select customer_id from ordering_order", String.class)).isEqualTo("asha");
        assertThat(db.queryForObject("""
                select r.state || ' ' || l.sku || ' ' || l.quantity
                from inventory_reservation r
                join inventory_reservation_line l using (order_id)
                join ordering_order o on o.id = r.order_id""", String.class)).isEqualTo("HELD KEYBOARD 2");
    }

    @Test
    void placesTwoOrdersWhenTheSameOrderIsSubmittedTwice() throws Exception {
        place("asha", TWO_KEYBOARDS).andExpect(status().isCreated());
        place("asha", TWO_KEYBOARDS).andExpect(status().isCreated());

        assertThat(available("KEYBOARD")).isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from ordering_order", Integer.class)).isEqualTo(2);
    }

    @Test // E01-REQ-03
    void keepsThePriceFromWhenItWasPlaced() throws Exception {
        place("asha", TWO_KEYBOARDS).andExpect(status().isCreated());

        db.update("update inventory_stock_item set unit_price = 99.00 where sku = 'KEYBOARD'");

        assertThat(db.queryForObject("select unit_price from ordering_order_line", BigDecimal.class))
                .isEqualByComparingTo("79.90");
        assertThat(db.queryForObject("select total from ordering_order", BigDecimal.class))
                .isEqualByComparingTo("159.80");
    }

    @Test // E01-REQ-04
    void refusesTheWholeOrderWhenOneProductIsShort() throws Exception {
        place("asha", """
                {"lines": [{"sku": "KEYBOARD", "quantity": 1}, {"sku": "MONITOR", "quantity": 2}]}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Not enough stock for product MONITOR"));

        assertNothingChanged();
    }

    @ParameterizedTest // E01-REQ-05
    @ValueSource(strings = {
            "{}",
            "{\"lines\": []}",
            "{\"lines\": [null]}",
            "{\"lines\": [{\"sku\": \"KEYBOARD\", \"quantity\": 1}, {\"sku\": \"UNKNOWN\", \"quantity\": 1}]}",
            "{\"lines\": [{\"sku\": \"MONITOR\", \"quantity\": 2}, {\"sku\": \"UNKNOWN\", \"quantity\": 1}]}",
            "{\"lines\": [{\"sku\": \"KEYBOARD\", \"quantity\": 1}, {\"sku\": \"KEYBOARD\", \"quantity\": 1}]}",
            "{\"lines\": [{\"sku\": \"KEYBOARD\", \"quantity\": 0}]}",
            "{\"lines\": [{\"sku\": \"KEYBOARD\", \"quantity\": 1.9}]}",
            "{\"lines\": [{\"quantity\": 1}]}"})
    void refusesAnInvalidOrder(String body) throws Exception {
        place("asha", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertNothingChanged();
    }

    @Test // E01-REQ-06, INV-5
    void recordsWhenAndWhyTheOrderWasPlaced() throws Exception {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS); // PostgreSQL keeps microseconds
        place("asha", TWO_KEYBOARDS).andExpect(status().isCreated());

        assertThat(db.queryForList("select state, reason, occurred_at from ordering_order_history"))
                .singleElement()
                .satisfies(change -> {
                    assertThat(change.get("state")).isEqualTo("PLACED");
                    assertThat(change.get("reason")).isEqualTo("Stock reserved");
                    assertThat(((Timestamp) change.get("occurred_at")).toInstant()).isBetween(before, Instant.now());
                });
    }

    @Test // E01-REQ-09
    void requiresACustomerLogin() throws Exception {
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(TWO_KEYBOARDS))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(TWO_KEYBOARDS)
                        .with(httpBasic("asha", "wrong")))
                .andExpect(status().isUnauthorized());
        place("warehouse", TWO_KEYBOARDS).andExpect(status().isForbidden());

        assertNothingChanged();
    }

    @Test // E01-REQ-10, OKR-2
    void measuresResponseTimeOfEveryAnswer() throws Exception {
        place("asha", TWO_KEYBOARDS).andExpect(status().isCreated());
        long before = placeOrderTimer().count();

        place("asha", TWO_KEYBOARDS).andExpect(status().isCreated());
        place("asha", TWO_KEYBOARDS).andExpect(status().isConflict());
        place("asha", "{}").andExpect(status().isBadRequest());

        assertThat(placeOrderTimer().count()).isEqualTo(before + 3);
        mvc.perform(get("/actuator/metrics/http.server.requests.percentile?tag=phi:0.95&tag=uri:/orders")
                        .with(httpBasic("warehouse", "warehouse")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.measurements[0].value").value(greaterThan(0.0)));
    }

    @Test // OKR-2
    void keepsResponseTimesForAWeek() {
        assertThat(metricsProperties.getDistribution().getExpiry())
                .containsEntry("http.server.requests", Duration.ofDays(7));
    }

    @Test // INV-2
    void sellsTheLastUnitOnlyOnce() throws Exception {
        List<Integer> answers = placeTogether(Collections.nCopies(10, """
                {"lines": [{"sku": "MONITOR", "quantity": 1}]}"""));

        assertThat(answers).hasSize(10).containsOnlyOnce(201).containsOnly(201, 409);
        assertThat(available("MONITOR")).isZero();
        assertThat(db.queryForObject("select count(*) from ordering_order", Integer.class)).isEqualTo(1);
    }

    @Test // INV-2, AD-3
    void doesNotDeadlockWhenOrdersListProductsInOppositeOrder() throws Exception {
        db.update("update inventory_stock_item set available = 1000");
        var bodies = new ArrayList<String>();
        for (int i = 0; i < 100; i++) {
            bodies.add("""
                    {"lines": [{"sku": "KEYBOARD", "quantity": 1}, {"sku": "MOUSE", "quantity": 1}]}""");
            bodies.add("""
                    {"lines": [{"sku": "MOUSE", "quantity": 1}, {"sku": "KEYBOARD", "quantity": 1}]}""");
        }

        assertThat(placeTogether(bodies)).hasSize(200).containsOnly(201);
    }

    /** Sends the orders from 10 customers at once and returns the HTTP statuses. */
    private List<Integer> placeTogether(List<String> bodies) throws Exception {
        var statuses = new ArrayList<Integer>();
        try (var threads = Executors.newFixedThreadPool(10)) {
            for (var answer : threads.invokeAll(bodies.stream()
                    .map(body -> (Callable<Integer>) () -> place("asha", body).andReturn().getResponse().getStatus())
                    .toList())) {
                statuses.add(answer.get());
            }
        }
        return statuses;
    }

    private ResultActions place(String user, String body) throws Exception {
        return mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .with(httpBasic(user, user)));
    }

    private int available(String sku) {
        return db.queryForObject("select available from inventory_stock_item where sku = ?", Integer.class, sku);
    }

    /** Fails if answers are split over several timers, because their percentiles cannot be combined. */
    private Timer placeOrderTimer() {
        assertThat(metrics.find("http.server.requests").tag("uri", "/orders").timers()).hasSize(1);
        return metrics.get("http.server.requests").tag("uri", "/orders").timer();
    }

    private void assertNothingChanged() {
        assertThat(available("KEYBOARD")).isEqualTo(5);
        assertThat(available("MONITOR")).isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from ordering_order", Integer.class)).isZero();
        assertThat(db.queryForObject("select count(*) from inventory_reservation", Integer.class)).isZero();
    }
}
