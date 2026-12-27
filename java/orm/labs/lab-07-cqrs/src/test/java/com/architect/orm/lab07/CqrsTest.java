package com.architect.orm.lab07;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import org.hibernate.SessionFactory;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CqrsTest {

    EntityManagerFactory emf;
    OrderCommands commands;
    OrderReports reports;

    @BeforeEach
    void start() {
        emf = new HibernatePersistenceConfiguration("lab07")
                .managedClasses(SalesOrder.class, SalesOrderLine.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:lab07")
                .property("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .property("hibernate.generate_statistics", true)
                .createEntityManagerFactory();
        commands = new OrderCommands(emf);
        reports = new OrderReports(emf);
    }

    @AfterEach
    void stop() {
        emf.close();
    }

    @Test
    void writeModelEnforcesTheRules() {
        Long id = commands.create("Acme");
        assertThatThrownBy(() -> commands.confirm(id)).hasMessageContaining("empty order");

        commands.addLine(id, "KB-1", 1, new BigDecimal("50.00"));
        commands.confirm(id);

        assertThatThrownBy(() -> commands.addLine(id, "MS-1", 1, BigDecimal.ONE))
                .hasMessageContaining("confirmed order");
    }

    @Test
    void readModelAnswersInOneStatementWithoutLoadingEntities() {
        Long acme = commands.create("Acme");
        commands.addLine(acme, "KB-1", 2, new BigDecimal("50.00"));
        commands.addLine(acme, "MS-1", 1, new BigDecimal("25.00"));
        commands.confirm(acme);
        commands.create("Globex");
        Statistics statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        var summaries = reports.summaries();

        assertThat(summaries).hasSize(2);
        assertThat(summaries.getFirst().status()).isEqualTo(SalesOrder.Status.CONFIRMED);
        assertThat(summaries.getFirst().lines()).isEqualTo(2);
        assertThat(summaries.getFirst().total()).isEqualByComparingTo("125.00");
        assertThat(summaries.getLast().total()).isZero();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(statistics.getEntityLoadCount()).isZero();
    }
}
