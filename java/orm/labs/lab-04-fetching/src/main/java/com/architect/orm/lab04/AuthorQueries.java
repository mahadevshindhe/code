package com.architect.orm.lab04;

import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.hibernate.Session;

/** Six ways to load the same data. The tests count the SQL statements each one costs. */
public class AuthorQueries {

    public record AuthorBookCount(String name, long books) {
    }

    private final EntityManager em;

    public AuthorQueries(EntityManager em) {
        this.em = em;
    }

    /** Looks harmless, but each author's books are loaded by a separate query on first access. */
    public List<Author> naive() {
        return em.createQuery("select a from Author a order by a.id", Author.class).getResultList();
    }

    public List<Author> withJoinFetch() {
        return em.createQuery("select a from Author a left join fetch a.books order by a.id", Author.class)
                .getResultList();
    }

    public List<Author> withEntityGraph() {
        EntityGraph<Author> graph = em.createEntityGraph(Author.class);
        graph.addAttributeNodes("books");
        return em.createQuery("select a from Author a order by a.id", Author.class)
                .setHint("jakarta.persistence.fetchgraph", graph)
                .getResultList();
    }

    /** Still lazy, but touching one collection loads up to batchSize of them. */
    public List<Author> withBatchFetching(int batchSize) {
        em.unwrap(Session.class).setFetchBatchSize(batchSize);
        return naive();
    }

    /** No entities at all: the right choice for lists and reports. */
    public List<AuthorBookCount> asProjection() {
        return em.createQuery("""
                select new com.architect.orm.lab04.AuthorQueries$AuthorBookCount(a.name, count(b))
                from Author a left join a.books b
                group by a.id, a.name
                order by a.id""", AuthorBookCount.class).getResultList();
    }

    /** Pages over ids first. Needed before Hibernate 7.4, and still useful when the filter and the fetch differ. */
    public List<Author> pageWithBooks(int first, int size) {
        List<Long> ids = em.createQuery("select a.id from Author a order by a.id", Long.class)
                .setFirstResult(first)
                .setMaxResults(size)
                .getResultList();
        return em.createQuery("select a from Author a left join fetch a.books where a.id in :ids order by a.id",
                        Author.class)
                .setParameter("ids", ids)
                .getResultList();
    }
}
