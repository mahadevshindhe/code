package com.example.shop.service;

import com.example.shop.domain.OutboxEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;

/**
 * CQRS read model (topic 106): consumes OrderPlaced events and maintains customer_order_stats.
 * Idempotent: the event id goes into processed_event in the same transaction, so a redelivered
 * event is ignored.
 */
@Component
public class CustomerStatsProjector {
    private final JdbcTemplate jdbc;

    public CustomerStatsProjector(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public boolean on(OutboxEvent event) {
        if (!"OrderPlaced".equals(event.getEventType())) return false;
        if (jdbc.update("INSERT IGNORE INTO processed_event (event_id) VALUES (?)", event.getId()) == 0) {
            return false;                                          // already processed
        }
        // MySQL's JSON functions read the message payload: no JSON library needed for this lab
        jdbc.update("""
                INSERT INTO customer_order_stats (customer_id, order_count, total_spent, last_order_at)
                SELECT * FROM (
                  SELECT CAST(JSON_EXTRACT(?, '$.customerId') AS UNSIGNED) AS c, 1 AS n,
                         CAST(JSON_EXTRACT(?, '$.total') AS DECIMAL(14,2)) AS t, ? AS a) s
                ON DUPLICATE KEY UPDATE order_count = order_count + 1,
                                        total_spent = total_spent + s.t,
                                        last_order_at = GREATEST(last_order_at, s.a)""",
                event.getPayload(), event.getPayload(), Timestamp.from(event.getCreatedAt()));
        return true;
    }
}
