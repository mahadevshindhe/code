package com.architect.orm.lab02;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.FlushModeType;
import org.hibernate.SessionFactory;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EntityLifecycleTest {

    EntityManagerFactory emf;
    Statistics statistics;
    Long aliceId;

    @BeforeEach
    void start() {
        emf = new HibernatePersistenceConfiguration("lab02")
                .managedClass(Customer.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:lab02")
                .property("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .property("hibernate.generate_statistics", true)
                .createEntityManagerFactory();
        aliceId = emf.callInTransaction(em -> {
            Customer alice = new Customer("Alice");
            em.persist(alice);
            return alice.getId();
        });
        statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @AfterEach
    void stop() {
        emf.close();
    }

    @Test
    void persistenceContextIsAnIdentityMap() {
        emf.runInTransaction(em -> {
            Customer byId = em.find(Customer.class, aliceId);
            Customer byQuery = em.createQuery("from Customer where name = 'Alice'", Customer.class).getSingleResult();
            assertThat(byQuery).isSameAs(byId);
        });
    }

    @Test
    void managedChangesAreWrittenWithoutCallingSave() {
        emf.runInTransaction(em -> em.find(Customer.class, aliceId).rename("Alicia"));

        assertThat(nameInDatabase()).isEqualTo("Alicia");
        assertThat(statistics.getEntityUpdateCount()).isEqualTo(1);
    }

    @Test
    void persistAssignsAnIdButInsertsOnlyAtFlush() {
        emf.runInTransaction(em -> {
            Customer bob = new Customer("Bob");
            em.persist(bob);
            assertThat(bob.getId()).isNotNull();
            assertThat(statistics.getEntityInsertCount()).isZero();

            em.flush();
            assertThat(statistics.getEntityInsertCount()).isEqualTo(1);
        });
    }

    @Test
    void queryOnTheSameTableTriggersAnAutomaticFlush() {
        emf.runInTransaction(em -> {
            em.persist(new Customer("Bob"));
            assertThat(countCustomers(em, FlushModeType.AUTO)).isEqualTo(2);
        });
    }

    @Test
    void commitFlushModeHidesPendingChangesFromQueries() {
        emf.runInTransaction(em -> {
            em.persist(new Customer("Bob"));
            assertThat(countCustomers(em, FlushModeType.COMMIT)).isEqualTo(1);
        });
    }

    @Test
    void detachedChangesAreSilentlyLost() {
        Customer detached = emf.callInTransaction(em -> em.find(Customer.class, aliceId));

        detached.rename("Lost");
        emf.runInTransaction(em -> { });

        assertThat(nameInDatabase()).isEqualTo("Alice");
    }

    @Test
    void mergeCopiesStateOntoAnotherInstance() {
        Customer detached = emf.callInTransaction(em -> em.find(Customer.class, aliceId));
        detached.rename("Merged");

        emf.runInTransaction(em -> {
            Customer managed = em.merge(detached);
            assertThat(managed).isNotSameAs(detached);
            assertThat(em.contains(managed)).isTrue();
            assertThat(em.contains(detached)).isFalse();
        });

        assertThat(nameInDatabase()).isEqualTo("Merged");
    }

    @Test
    void rollbackRevertsTheDatabaseButNotTheObject() {
        try (EntityManager em = emf.createEntityManager()) {
            em.getTransaction().begin();
            Customer alice = em.find(Customer.class, aliceId);
            alice.rename("Changed");
            em.flush();
            em.getTransaction().rollback();

            assertThat(alice.getName()).isEqualTo("Changed");
        }
        assertThat(nameInDatabase()).isEqualTo("Alice");
    }

    private String nameInDatabase() {
        return emf.callInTransaction(em -> em.find(Customer.class, aliceId).getName());
    }

    private static long countCustomers(EntityManager em, FlushModeType flushMode) {
        return em.createQuery("select count(c) from Customer c", Long.class)
                .setFlushMode(flushMode)
                .getSingleResult();
    }
}
