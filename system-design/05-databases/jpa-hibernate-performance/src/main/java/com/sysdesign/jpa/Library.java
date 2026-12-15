package com.sysdesign.jpa;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.PersistenceConfiguration;

import java.util.List;
import java.util.function.Function;

/**
 * A Hibernate 7 + HikariCP + H2 setup without Spring, bootstrapped with Jakarta Persistence 3.2's
 * {@link PersistenceConfiguration}. Each method is one fetching or writing strategy; the round-trip
 * counter shows what it costs.
 */
public final class Library implements AutoCloseable {

    private final HikariDataSource pool;
    private final RoundTripCounter counter = new RoundTripCounter();
    private final EntityManagerFactory emf;

    /**
     * @param jdbcBatchSize  {@code hibernate.jdbc.batch_size}; 0 disables batching
     * @param batchFetchSize {@code hibernate.default_batch_fetch_size}; 0 leaves lazy loading one-by-one
     */
    public Library(String dbName, int jdbcBatchSize, int batchFetchSize) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl("jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1");
        hc.setUsername("sa");
        hc.setPassword("");
        hc.setMaximumPoolSize(4);
        hc.setAutoCommit(false); // Hibernate manages transactions; skips a setAutoCommit per checkout
        pool = new HikariDataSource(hc);

        PersistenceConfiguration cfg = new PersistenceConfiguration(dbName)
                .managedClass(Author.class)
                .managedClass(Book.class)
                .property(PersistenceConfiguration.SCHEMAGEN_DATABASE_ACTION, "drop-and-create")
                .property("hibernate.connection.datasource", counter.wrap(pool))
                .property("hibernate.connection.provider_disables_autocommit", true)
                .property("hibernate.jdbc.batch_size", jdbcBatchSize)
                .property("hibernate.order_inserts", true);
        if (batchFetchSize > 0) {
            cfg.property("hibernate.default_batch_fetch_size", batchFetchSize);
        }
        emf = cfg.createEntityManagerFactory();
    }

    public long roundTrips() {
        return counter.get();
    }

    public void resetRoundTrips() {
        counter.reset();
    }

    public <T> T inTransaction(Function<EntityManager, T> work) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction tx = em.getTransaction();
        try {
            tx.begin();
            T result = work.apply(em);
            tx.commit();
            return result;
        } catch (RuntimeException e) {
            if (tx.isActive()) {
                tx.rollback();
            }
            throw e;
        } finally {
            em.close();
        }
    }

    public void seed(int authors, int booksEach) {
        inTransaction(em -> {
            for (int a = 0; a < authors; a++) {
                Author author = new Author("author-" + a);
                em.persist(author);
                for (int b = 0; b < booksEach; b++) {
                    em.persist(new Book("book-" + a + "-" + b, author));
                }
            }
            return null;
        });
    }

    /** The N+1 problem: 1 query for the authors, then 1 per author when its lazy collection is touched. */
    public int lazyLoop() {
        return inTransaction(em -> em.createQuery("select a from Author a order by a.id", Author.class)
                .getResultList().stream().mapToInt(a -> a.getBooks().size()).sum());
    }

    /** JOIN FETCH: one query, authors and books together (Hibernate 6+ de-duplicates the parent rows). */
    public int joinFetch() {
        return inTransaction(em -> em.createQuery("select a from Author a left join fetch a.books order by a.id", Author.class)
                .getResultList().stream().mapToInt(a -> a.getBooks().size()).sum());
    }

    /** Entity graph: the same fetch plan chosen at call time, e.g. Spring Data's @EntityGraph on a repository method. */
    public int entityGraph() {
        return inTransaction(em -> {
            EntityGraph<Author> graph = em.createEntityGraph(Author.class);
            graph.addAttributeNodes("books");
            return em.createQuery("select a from Author a", Author.class)
                    .setHint("jakarta.persistence.fetchgraph", graph)
                    .getResultList().stream().mapToInt(a -> a.getBooks().size()).sum();
        });
    }

    /** Projection straight into a record: one query, nothing managed. */
    public List<AuthorBookCount> bookCounts() {
        return inTransaction(em -> em.createQuery(
                "select new com.sysdesign.jpa.AuthorBookCount(a.name, count(b)) from Author a left join a.books b "
                        + "group by a.name order by a.name", AuthorBookCount.class).getResultList());
    }

    /** Bulk insert: flush and clear every 50 so the persistence context stays small. */
    public void insertBooks(int count) {
        inTransaction(em -> {
            Author author = new Author("prolific");
            em.persist(author);
            Long authorId = null;
            for (int i = 1; i <= count; i++) {
                Author ref = authorId == null ? author : em.getReference(Author.class, authorId);
                em.persist(new Book("bulk-" + i, ref));
                if (i % 50 == 0) {
                    em.flush();
                    authorId = author.getId();
                    em.clear();
                }
            }
            return null;
        });
    }

    @Override
    public void close() {
        emf.close();
        pool.close();
    }
}
