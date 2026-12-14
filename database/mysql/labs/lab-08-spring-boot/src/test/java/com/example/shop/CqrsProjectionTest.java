package com.example.shop;

import com.example.shop.domain.OutboxEvent;
import com.example.shop.repo.OutboxRepository;
import com.example.shop.service.CustomerStatsProjector;
import com.example.shop.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Topic 106: a read model built from events, idempotent under redelivery. */
class CqrsProjectionTest extends AbstractMySqlIT {

    @Autowired OrderService orderService;
    @Autowired OutboxRepository outbox;
    @Autowired CustomerStatsProjector projector;

    @Test
    void projectionAggregatesEventsAndIgnoresDuplicates() {
        long alice = newCustomer("alice@example.com").getId();
        long bob = newCustomer("bob@example.com").getId();
        long p = newProduct("CQRS", "7.50", 100).getId();
        orderService.placeOrder(alice, p, 1);
        orderService.placeOrder(alice, p, 2);
        orderService.placeOrder(bob, p, 4);

        List<OutboxEvent> events = outbox.findAll();
        events.forEach(projector::on);                               // normal delivery
        assertThat(projector.on(events.getFirst())).isFalse();       // at-least-once redelivery: ignored

        Map<String, Object> aliceStats = jdbc.queryForMap(
                "SELECT order_count, total_spent FROM customer_order_stats WHERE customer_id = ?", alice);
        assertThat(aliceStats.get("order_count")).isEqualTo(2);
        assertThat((BigDecimal) aliceStats.get("total_spent")).isEqualByComparingTo("22.50");   // 7.50 + 15.00
        assertThat(jdbc.queryForObject("SELECT order_count FROM customer_order_stats WHERE customer_id = ?",
                Integer.class, bob)).isEqualTo(1);
    }
}
