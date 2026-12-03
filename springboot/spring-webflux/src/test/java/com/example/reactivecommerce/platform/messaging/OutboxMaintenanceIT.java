package com.example.reactivecommerce.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;

import com.example.reactivecommerce.TestcontainersConfiguration;

import io.micrometer.core.instrument.MeterRegistry;

/** Same context configuration as the other ITs, so it reuses their cached context and containers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class OutboxMaintenanceIT {

    @Autowired
    OutboxMaintenance maintenance;

    @Autowired
    DatabaseClient db;

    @Autowired
    MeterRegistry meters;

    @Test
    void retentionDeletesOnlyPublishedRowsOlderThanTheRetentionPeriod() {
        Instant now = Instant.now();
        UUID old = insertPublished(now.minus(Duration.ofDays(8)));
        UUID recent = insertPublished(now.minus(Duration.ofDays(1)));

        Long deleted = maintenance.runOnce().block(Duration.ofSeconds(10)); // test thread only
        assertThat(deleted).isGreaterThanOrEqualTo(1);
        assertThat(exists(old)).isFalse();
        assertThat(exists(recent)).isTrue();
        assertThat(meters.get("commerce.outbox.pending").gauge().value()).isGreaterThanOrEqualTo(0);
    }

    private UUID insertPublished(Instant at) {
        UUID id = UUID.randomUUID();
        db.sql("""
                INSERT INTO outbox_events (id, topic, message_key, event_type, envelope, created_at, published_at)
                VALUES (:id, 'test.topic', 'k', 'Test', '{}', :at, :at)""")
                .bind("id", id).bind("at", at)
                .fetch().rowsUpdated().block(Duration.ofSeconds(5));
        return id;
    }

    private boolean exists(UUID id) {
        return db.sql("SELECT 1 FROM outbox_events WHERE id = :id").bind("id", id)
                .map((row, meta) -> 1).one().hasElement().block(Duration.ofSeconds(5));
    }
}
