package com.architect.orm.lab06;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.function.Function;
import org.hibernate.SessionFactory;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CachingAndBatchingTest {

    static final String URL = "jdbc:h2:mem:lab06";
    static final int ROWS = 200;
    static final int BATCH_SIZE = 50;

    EntityManagerFactory emf;
    Statistics statistics;

    @BeforeEach
    void start() {
        emf = new HibernatePersistenceConfiguration("lab06")
                .managedClasses(Country.class, SequenceEvent.class, IdentityEvent.class)
                .property("jakarta.persistence.jdbc.url", URL)
                .property("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .property("hibernate.generate_statistics", true)
                .property("hibernate.jdbc.batch_size", BATCH_SIZE)
                .property("hibernate.cache.use_second_level_cache", true)
                .property("hibernate.cache.region.factory_class", "jcache")
                .property("hibernate.javax.cache.missing_cache_strategy", "create")
                .createEntityManagerFactory();
        emf.runInTransaction(em -> em.persist(new Country("IN", "India")));
        emf.getCache().evictAll();
        statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @AfterEach
    void stop() {
        emf.close();
    }

    @Test
    void secondLevelCacheIsSharedAcrossPersistenceContexts() {
        countryName();
        countryName();

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(statistics.getSecondLevelCacheHitCount()).isEqualTo(1);
    }

    @Test
    void changesMadeOutsideHibernateLeaveTheCacheStale() throws SQLException {
        countryName();
        try (var connection = DriverManager.getConnection(URL); var statement = connection.createStatement()) {
            statement.executeUpdate("update Country set name = 'Bharat' where code = 'IN'");
        }

        assertThat(countryName()).as("served from cache").isEqualTo("India");

        emf.getCache().evict(Country.class, "IN");
        assertThat(countryName()).isEqualTo("Bharat");
    }

    @Test
    void bulkUpdateBypassesThePersistenceContext() {
        emf.runInTransaction(em -> {
            Country india = em.find(Country.class, "IN");
            em.createQuery("update Country set name = 'Bharat'").executeUpdate();

            assertThat(india.getName()).isEqualTo("India");
            em.refresh(india);
            assertThat(india.getName()).isEqualTo("Bharat");
        });
    }

    @Test
    void sequenceIdsAllowInsertBatching() {
        assertThat(statementsToInsert(SequenceEvent::new)).isLessThan(ROWS / 10);
    }

    @Test
    void identityIdsDisableInsertBatching() {
        assertThat(statementsToInsert(IdentityEvent::new)).isGreaterThanOrEqualTo(ROWS);
    }

    private String countryName() {
        return emf.callInTransaction(em -> em.find(Country.class, "IN").getName());
    }

    private long statementsToInsert(Function<String, Object> factory) {
        emf.runInTransaction(em -> {
            for (int i = 1; i <= ROWS; i++) {
                em.persist(factory.apply("event " + i));
                if (i % BATCH_SIZE == 0) {
                    // Keeps the persistence context small on long imports.
                    em.flush();
                    em.clear();
                }
            }
        });
        return statistics.getPrepareStatementCount();
    }
}
