package com.architect.orm.lab08;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.architect.orm.lab08.Invoice.Status;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
class InvoiceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18.7-alpine");
        }
    }

    @Autowired InvoiceService service;
    @Autowired InvoiceRepository invoices;
    @Autowired TenantContext tenants;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory emf;

    Statistics statistics;

    @BeforeEach
    void seed() {
        jdbc.execute("truncate table invoice");
        for (int i = 1; i <= 5; i++) {
            String number = "INV-" + i;
            BigDecimal amount = new BigDecimal(i * 100);
            asAcme(() -> service.issue(number, amount));
        }
        statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @Test
    void flywayCreatedTheSchemaAndHibernateValidatedIt() {
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void dirtyCheckingPersistsPaymentWithoutSave() {
        Long id = asAcme(() -> service.issue("INV-9", BigDecimal.TEN));

        asAcme(() -> {
            service.pay(id);
            return null;
        });

        Invoice paid = asAcme(() -> invoices.findById(id).orElseThrow());
        assertThat(paid.getStatus()).isEqualTo(Status.PAID);
        assertThat(paid.getCreatedAt()).as("set by auditing").isNotNull();
    }

    @Test
    void pageCountsButSliceDoesNot() {
        var page = asAcme(() -> invoices.findPageByStatus(Status.OPEN, PageRequest.of(0, 2)));
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);

        statistics.clear();
        var slice = asAcme(() -> invoices.findSliceByStatus(Status.OPEN, PageRequest.of(0, 2)));
        assertThat(slice.hasNext()).isTrue();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void recordProjectionLoadsNoEntities() {
        var rows = asAcme(() -> invoices.findRowsByStatusOrderByNumber(Status.OPEN));

        assertThat(rows).hasSize(5).first().extracting(InvoiceRepository.InvoiceRow::number).isEqualTo("INV-1");
        assertThat(statistics.getEntityLoadCount()).isZero();
    }

    @Test
    void specificationsCompose() {
        var filter = InvoiceSpecifications.hasStatus(Status.OPEN)
                .and(InvoiceSpecifications.amountAtLeast(new BigDecimal("400")));

        assertThat(asAcme(() -> invoices.findAll(filter)))
                .extracting(Invoice::getNumber).containsExactlyInAnyOrder("INV-4", "INV-5");
    }

    @Test
    void tenantsCannotSeeEachOthersInvoices() {
        Long globexId = tenants.callAs("globex", () -> service.issue("INV-1", BigDecimal.ONE));

        assertThat(asAcme(() -> invoices.findById(globexId))).isEmpty();
        assertThat(tenants.callAs("globex", () -> invoices.findAll())).hasSize(1);
    }

    @Test
    void nativeSqlIsNotFilteredByTenant() {
        tenants.callAs("globex", () -> service.issue("INV-1", BigDecimal.ONE));

        assertThat(asAcme(() -> invoices.countAcrossAllTenants())).isEqualTo(6);
    }

    @Test
    void missingTenantReadsNothingAndCannotWrite() {
        assertThat(invoices.findAll()).isEmpty();
        assertThatThrownBy(() -> service.issue("INV-X", BigDecimal.ONE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private <T> T asAcme(Supplier<T> action) {
        return tenants.callAs("acme", action);
    }
}
