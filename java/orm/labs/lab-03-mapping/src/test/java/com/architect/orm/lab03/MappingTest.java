package com.architect.orm.lab03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.util.List;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MappingTest {

    EntityManagerFactory emf;

    @BeforeEach
    void start() {
        emf = new HibernatePersistenceConfiguration("lab03")
                .managedClasses(PurchaseOrder.class, OrderLine.class, Money.class,
                        Payment.class, Payment.Card.class, Payment.BankTransfer.class,
                        Shipment.class, Shipment.Courier.class, Shipment.StorePickup.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:lab03")
                .property("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .createEntityManagerFactory();
    }

    @AfterEach
    void stop() {
        emf.close();
    }

    @Test
    void savingTheRootSavesTheWholeAggregate() {
        Long id = saveOrderWithTwoLines();

        emf.runInTransaction(em -> {
            PurchaseOrder order = em.find(PurchaseOrder.class, id);
            assertThat(order.getLines()).extracting(OrderLine::getSku).containsExactlyInAnyOrder("KB-1", "MS-1");
            assertThat(order.total()).isEqualTo(eur("125.00"));
        });
    }

    @Test
    void orphanRemovalDeletesTheRowWhenALineLeavesTheAggregate() {
        Long id = saveOrderWithTwoLines();

        emf.runInTransaction(em -> em.find(PurchaseOrder.class, id).removeLine("MS-1"));

        emf.runInTransaction(em -> assertThat(count(em, "select count(l) from OrderLine l")).isEqualTo(1));
    }

    @Test
    void linesCannotBeAddedBehindTheRootsBack() {
        PurchaseOrder order = new PurchaseOrder(7L);

        assertThatThrownBy(() -> order.getLines().add(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void valueObjectIsFlattenedIntoTheOwnersTable() {
        assertThat(columnsOf("ORDERLINE")).contains("AMOUNT", "CURRENCY", "ORDER_ID");
        assertThat(columnsOf("MONEY")).isEmpty();
    }

    @Test
    void singleTableKeepsTheHierarchyInOneTable() {
        emf.runInTransaction(em -> {
            em.persist(new Payment.Card("4242"));
            em.persist(new Payment.BankTransfer("DE89370400440532013000"));
        });

        assertThat(columnsOf("PAYMENT")).contains("DTYPE", "LASTFOURDIGITS", "IBAN");
        emf.runInTransaction(em -> assertThat(em.createQuery("from Payment", Payment.class).getResultList())
                .hasAtLeastOneElementOfType(Payment.Card.class)
                .hasAtLeastOneElementOfType(Payment.BankTransfer.class));
    }

    @Test
    void joinedSplitsTheHierarchyAcrossTables() {
        emf.runInTransaction(em -> em.persist(new Shipment.Courier("TRACK-1")));

        assertThat(columnsOf("SHIPMENT")).doesNotContain("TRACKINGNUMBER");
        emf.runInTransaction(em -> assertThat(em.createQuery("from Shipment", Shipment.class).getSingleResult())
                .isInstanceOf(Shipment.Courier.class));
    }

    private Long saveOrderWithTwoLines() {
        return emf.callInTransaction(em -> {
            PurchaseOrder order = new PurchaseOrder(7L);
            order.addLine("KB-1", 2, eur("50.00"));
            order.addLine("MS-1", 1, eur("25.00"));
            em.persist(order);
            return order.getId();
        });
    }

    private static Money eur(String amount) {
        return new Money(new BigDecimal(amount), "EUR");
    }

    private static long count(EntityManager em, String jpql) {
        return em.createQuery(jpql, Long.class).getSingleResult();
    }

    @SuppressWarnings("unchecked")
    private List<String> columnsOf(String table) {
        return emf.callInTransaction(em -> (List<String>) em.createNativeQuery(
                        "select upper(column_name) from information_schema.columns where upper(table_name) = :table", String.class)
                .setParameter("table", table)
                .getResultList());
    }
}
