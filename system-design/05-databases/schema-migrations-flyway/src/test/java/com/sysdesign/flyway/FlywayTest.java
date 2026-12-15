package com.sysdesign.flyway;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FlywayTest {

    @Test
    void expandKeepsOldAndNewColumnsReadable() throws Exception {
        String url = Migrations.url("t-expand");
        Migrations.flyway(url, "3", Migrations.CLASSPATH).migrate();
        assertEquals(List.of("Ada Lovelace"), Migrations.query(url, FlywayDemo.OLD_APP_QUERY));
        assertEquals(List.of("Ada | Lovelace"), Migrations.query(url, FlywayDemo.NEW_APP_QUERY));
    }

    @Test
    void contractRemovesTheOldColumnAndJavaMigrationRuns() throws Exception {
        String url = Migrations.url("t-contract");
        Migrations.flyway(url, "3", Migrations.CLASSPATH).migrate();
        Flyway latest = Migrations.flyway(url, null, Migrations.CLASSPATH);
        assertTrue(latest.migrate().migrationsExecuted >= 2, "V4 and V5 (plus R if it was still pending)");
        assertThrows(SQLException.class, () -> Migrations.query(url, FlywayDemo.OLD_APP_QUERY));
        assertEquals(List.of("Ada Lovelace | ada@example.com", "Alan Turing | alan@example.com", "Grace Hopper | grace@example.com"),
                Migrations.query(url, "SELECT display_name, email FROM customer_display ORDER BY id"));
        assertEquals(0, latest.migrate().migrationsExecuted, "migrate is idempotent");
    }

    @Test
    void historyTableRecordsEveryMigration() throws Exception {
        String url = Migrations.url("t-history");
        Flyway flyway = Migrations.flyway(url, null, Migrations.CLASSPATH);
        flyway.migrate();
        List<String> versions = Arrays.stream(flyway.info().applied())
                .map(m -> m.getVersion() == null ? "R" : m.getVersion().getVersion())
                .sorted()
                .toList();
        assertEquals(List.of("1", "2", "3", "4", "5", "R"), versions, "the repeatable migration has no version");
    }

    @Test
    void editingAnAppliedMigrationFailsValidation() throws Exception {
        assertFalse(FlywayDemo.validateAfterEditingV2(Migrations.url("t-checksum")));
    }
}
