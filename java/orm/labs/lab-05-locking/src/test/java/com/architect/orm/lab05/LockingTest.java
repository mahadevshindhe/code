package com.architect.orm.lab05;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class LockingTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7-alpine");

    static final int THREADS = 8;
    static final int DEPOSITS_PER_THREAD = 10;

    EntityManagerFactory emf;
    AccountService service;

    @BeforeEach
    void start() {
        emf = new HibernatePersistenceConfiguration("lab05")
                .managedClasses(UnversionedAccount.class, Account.class, Job.class)
                .property("jakarta.persistence.jdbc.url", POSTGRES.getJdbcUrl())
                .property("jakarta.persistence.jdbc.user", POSTGRES.getUsername())
                .property("jakarta.persistence.jdbc.password", POSTGRES.getPassword())
                .property("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .property("hibernate.connection.pool_size", THREADS)
                .createEntityManagerFactory();
        service = new AccountService(emf);
        emf.runInTransaction(em -> {
            em.persist(new UnversionedAccount(1L, 100));
            em.persist(new Account(1L, 100));
            for (long id = 1; id <= 4; id++) {
                em.persist(new Job(id));
            }
        });
    }

    @AfterEach
    void stop() {
        emf.close();
    }

    @Test
    void withoutAVersionTheFirstUpdateIsSilentlyLost() {
        try (EntityManager first = emf.createEntityManager(); EntityManager second = emf.createEntityManager()) {
            first.getTransaction().begin();
            second.getTransaction().begin();
            UnversionedAccount seenByFirst = first.find(UnversionedAccount.class, 1L);
            UnversionedAccount seenBySecond = second.find(UnversionedAccount.class, 1L);

            seenByFirst.deposit(10);
            first.getTransaction().commit();
            seenBySecond.deposit(5);
            second.getTransaction().commit();
        }

        long balance = emf.callInTransaction(em -> em.find(UnversionedAccount.class, 1L).getBalance());
        assertThat(balance).as("115 expected by the business, 10 was lost").isEqualTo(105);
    }

    @Test
    void versionTurnsTheLostUpdateIntoAnError() {
        try (EntityManager first = emf.createEntityManager(); EntityManager second = emf.createEntityManager()) {
            first.getTransaction().begin();
            second.getTransaction().begin();
            Account seenByFirst = first.find(Account.class, 1L);
            Account seenBySecond = second.find(Account.class, 1L);

            seenByFirst.deposit(10);
            first.getTransaction().commit();
            seenBySecond.deposit(5);

            assertThatThrownBy(() -> second.getTransaction().commit())
                    .hasCauseInstanceOf(OptimisticLockException.class);
        }
        assertThat(accountBalance()).isEqualTo(110);
    }

    @Test
    void optimisticRetryKeepsEveryDepositUnderContention() throws Exception {
        runConcurrently(() -> service.depositOptimistic(1L, 1, 200));

        assertThat(accountBalance()).isEqualTo(100 + THREADS * DEPOSITS_PER_THREAD);
    }

    @Test
    void pessimisticLockKeepsEveryDepositWithoutRetries() throws Exception {
        runConcurrently(() -> service.depositPessimistic(1L, 1));

        assertThat(accountBalance()).isEqualTo(100 + THREADS * DEPOSITS_PER_THREAD);
    }

    @Test
    void skipLockedGivesConcurrentWorkersDifferentJobs() {
        try (EntityManager worker1 = emf.createEntityManager(); EntityManager worker2 = emf.createEntityManager()) {
            worker1.getTransaction().begin();
            worker2.getTransaction().begin();

            assertThat(AccountService.claimJobs(worker1, 2)).extracting(Job::getId).containsExactly(1L, 2L);
            assertThat(AccountService.claimJobs(worker2, 2)).extracting(Job::getId).containsExactly(3L, 4L);

            worker1.getTransaction().rollback();
            worker2.getTransaction().rollback();
        }
    }

    private long accountBalance() {
        return emf.callInTransaction(em -> em.find(Account.class, 1L).getBalance());
    }

    private static void runConcurrently(Runnable deposit) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < THREADS * DEPOSITS_PER_THREAD; i++) {
                results.add(executor.submit(deposit));
            }
            for (Future<?> result : results) {
                result.get();
            }
        }
    }
}
