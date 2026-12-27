package com.architect.orm.lab04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.function.Function;
import org.hibernate.LazyInitializationException;
import org.hibernate.SessionFactory;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthorQueriesTest {

    static final int AUTHORS = 10;
    static final int BOOKS_EACH = 3;

    EntityManagerFactory emf;
    Statistics statistics;

    @BeforeEach
    void start() {
        emf = new HibernatePersistenceConfiguration("lab04")
                .managedClasses(Author.class, Book.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:lab04")
                .property("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .property("hibernate.generate_statistics", true)
                .property("hibernate.query.fail_on_pagination_over_collection_fetch", true)
                .createEntityManagerFactory();
        emf.runInTransaction(em -> {
            for (int a = 0; a < AUTHORS; a++) {
                Author author = new Author("Author " + a);
                for (int b = 0; b < BOOKS_EACH; b++) {
                    author.addBook("Book " + a + "." + b);
                }
                em.persist(author);
            }
        });
        statistics = emf.unwrap(SessionFactory.class).getStatistics();
    }

    @AfterEach
    void stop() {
        emf.close();
    }

    @Test
    void naiveLoadingCostsOnePlusNStatements() {
        assertThat(statementsToReadAllBooks(AuthorQueries::naive)).isEqualTo(1 + AUTHORS);
    }

    @Test
    void joinFetchCostsOneStatement() {
        assertThat(statementsToReadAllBooks(AuthorQueries::withJoinFetch)).isEqualTo(1);
    }

    @Test
    void entityGraphCostsOneStatement() {
        assertThat(statementsToReadAllBooks(AuthorQueries::withEntityGraph)).isEqualTo(1);
    }

    @Test
    void batchFetchingCostsOnePlusNDividedByBatchSize() {
        assertThat(statementsToReadAllBooks(queries -> queries.withBatchFetching(5))).isEqualTo(1 + AUTHORS / 5);
    }

    @Test
    void projectionCostsOneStatementAndLoadsNoEntities() {
        statistics.clear();

        var rows = emf.callInTransaction(em -> new AuthorQueries(em).asProjection());

        assertThat(rows).hasSize(AUTHORS).allMatch(row -> row.books() == BOOKS_EACH);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(statistics.getEntityLoadCount()).isZero();
    }

    @Test
    void twoStepPagingReturnsWholeAuthorsInTwoStatements() {
        statistics.clear();

        List<Author> page = emf.callInTransaction(em -> new AuthorQueries(em).pageWithBooks(2, 4));

        assertThat(page).extracting(Author::getName).containsExactly("Author 2", "Author 3", "Author 4", "Author 5");
        assertThat(page).allMatch(author -> author.getBooks().size() == BOOKS_EACH);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    /** Hibernate 7.4 limits authors in a subquery. Older versions read every row and paged in memory. */
    @Test
    void pagingOverACollectionFetchLimitsAuthorsNotRows() {
        statistics.clear();

        List<Author> page = emf.callInTransaction(em ->
                em.createQuery("select a from Author a left join fetch a.books order by a.id", Author.class)
                        .setFirstResult(2)
                        .setMaxResults(4)
                        .getResultList());

        assertThat(page).extracting(Author::getName).containsExactly("Author 2", "Author 3", "Author 4", "Author 5");
        assertThat(page).allMatch(author -> author.getBooks().size() == BOOKS_EACH);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(statistics.getEntityLoadCount()).isEqualTo(4 + 4 * BOOKS_EACH);
    }

    /** Ordering by a collection element rules out the subquery, so Hibernate would page in memory. */
    @Test
    void inMemoryPagingIsRejectedByConfiguration() {
        assertThatThrownBy(() -> emf.callInTransaction(em ->
                em.createQuery("select a from Author a left join fetch a.books b order by b.title", Author.class)
                        .setMaxResults(4)
                        .getResultList()))
                .hasStackTraceContaining("in-memory pagination");
    }

    @Test
    void lazyCollectionFailsAfterThePersistenceContextCloses() {
        List<Author> detached = emf.callInTransaction(em -> new AuthorQueries(em).naive());

        assertThatThrownBy(() -> detached.getFirst().getBooks().size())
                .isInstanceOf(LazyInitializationException.class);
    }

    private long statementsToReadAllBooks(Function<AuthorQueries, List<Author>> query) {
        statistics.clear();
        emf.runInTransaction(em -> {
            List<Author> authors = query.apply(new AuthorQueries(em));
            assertThat(authors).hasSize(AUTHORS).allMatch(author -> author.getBooks().size() == BOOKS_EACH);
        });
        return statistics.getPrepareStatementCount();
    }
}
