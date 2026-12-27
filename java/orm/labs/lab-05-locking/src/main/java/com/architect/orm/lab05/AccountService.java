package com.architect.orm.lab05;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.RollbackException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class AccountService {

    /** JPA hint value that Hibernate translates to SKIP LOCKED. */
    private static final int SKIP_LOCKED = -2;

    private final EntityManagerFactory emf;

    public AccountService(EntityManagerFactory emf) {
        this.emf = emf;
    }

    /** Each attempt is a new transaction with a new persistence context, so it re-reads current state. */
    public void depositOptimistic(Long id, long amount, int maxAttempts) {
        for (int attempt = 1; ; attempt++) {
            try {
                emf.runInTransaction(em -> em.find(Account.class, id).deposit(amount));
                return;
            } catch (OptimisticLockException | RollbackException e) {
                if (!isOptimisticConflict(e) || attempt == maxAttempts) {
                    throw e;
                }
                pause(attempt);
            }
        }
    }

    /** SELECT ... FOR UPDATE: later transactions queue on the row until this one ends. */
    public void depositPessimistic(Long id, long amount) {
        emf.runInTransaction(em -> em.find(Account.class, id, LockModeType.PESSIMISTIC_WRITE).deposit(amount));
    }

    /** Competing consumers: rows locked by another worker are skipped, not waited for. */
    public static List<Job> claimJobs(EntityManager em, int limit) {
        return em.createQuery("select j from Job j where j.done = false order by j.id", Job.class)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .setHint("jakarta.persistence.lock.timeout", SKIP_LOCKED)
                .setMaxResults(limit)
                .getResultList();
    }

    private static boolean isOptimisticConflict(RuntimeException e) {
        return e instanceof OptimisticLockException || e.getCause() instanceof OptimisticLockException;
    }

    private static void pause(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(1, 10L * attempt + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying", e);
        }
    }
}
