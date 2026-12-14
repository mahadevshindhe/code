package com.example.shop;

import com.example.shop.domain.OrderStatus;
import com.example.shop.domain.Product;
import com.example.shop.domain.PurchaseOrder;
import com.example.shop.repo.OrderRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Topics 92, 93, 102: Flyway-owned schema, Hibernate validation, dirty checking, versions, projections. */
class FlywayAndMappingTest extends AbstractMySqlIT {

    @Autowired Flyway flyway;
    @Autowired OrderRepository orders;

    @Test
    void flywayAppliedAllMigrationsAndHibernateValidatedThem() {
        // the Spring context only starts if ddl-auto=validate found every mapped column with a compatible type
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        List<String> applied = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank", String.class);
        assertThat(applied).containsExactly("1", "2");
    }

    @Test
    void dirtyCheckingWritesChangesWithoutSaveAndBumpsVersion() {
        long id = newProduct("DIRTY", "10.00", 5).getId();
        long updates = countStatements(() -> tx.executeWithoutResult(s -> {
            Product p = products.findById(id).orElseThrow();       // managed entity
            p.setPrice(new BigDecimal("12.50"));                    // no save() call
        }));
        assertThat(updates).isEqualTo(2);                           // SELECT + UPDATE at flush
        assertThat(jdbc.queryForObject("SELECT price FROM product WHERE id = ?", BigDecimal.class, id))
                .isEqualByComparingTo("12.50");
        assertThat(jdbc.queryForObject("SELECT version FROM product WHERE id = ?", Long.class, id)).isEqualTo(1);
    }

    @Test
    void dtoProjectionAndBulkUpdate() {
        var c = newCustomer("proj@example.com");
        var p = newProduct("PROJ", "5.00", 100);
        tx.executeWithoutResult(s -> {
            for (int i = 0; i < 3; i++) {
                PurchaseOrder o = new PurchaseOrder(customers.getReferenceById(c.getId()));
                o.addItem(products.getReferenceById(p.getId()), i + 1);
                o.setCreatedAt(Instant.now().minusSeconds(3600));
                orders.save(o);
            }
        });
        List<OrderRepository.OrderSummary> rows = orders.findByCustomerIdOrderById(c.getId());
        assertThat(rows).extracting(OrderRepository.OrderSummary::total)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("5.00"), new BigDecimal("10.00"), new BigDecimal("15.00"));

        Integer changed = tx.execute(s -> orders.bulkTransition(OrderStatus.NEW, OrderStatus.CANCELLED, Instant.now()));
        assertThat(changed).isEqualTo(3);                           // one UPDATE statement for all rows
        assertThat(orders.findByCustomerIdOrderById(c.getId()))
                .allSatisfy(r -> assertThat(r.status()).isEqualTo(OrderStatus.CANCELLED));
    }
}
