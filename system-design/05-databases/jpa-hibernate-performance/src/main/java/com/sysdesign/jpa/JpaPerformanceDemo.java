package com.sysdesign.jpa;

import java.util.function.ToIntFunction;

/** Runs every JPA/Hibernate scenario in order, printing database round trips. */
public class JpaPerformanceDemo {

    public static void main(String[] args) throws Exception {
        fetching();
        batching();
        pool();
    }

    /** Round trips used by {@code strategy} on a fresh library of 100 authors x 5 books. */
    public static long tripsFor(int batchFetchSize, ToIntFunction<Library> strategy) {
        try (Library lib = new Library("fetch" + batchFetchSize + "-" + System.nanoTime(), 50, batchFetchSize)) {
            lib.seed(100, 5);
            lib.resetRoundTrips();
            int books = strategy.applyAsInt(lib);
            if (books != 500) {
                throw new IllegalStateException("expected 500 books, got " + books);
            }
            return lib.roundTrips();
        }
    }

    static void fetching() {
        header("1. Load 100 authors and their 5 books each");
        System.out.printf("lazy loop (N+1)                 : %3d round trips%n", tripsFor(0, Library::lazyLoop));
        System.out.printf("lazy loop, batch_fetch_size=25  : %3d round trips%n", tripsFor(25, Library::lazyLoop));
        System.out.printf("JOIN FETCH                      : %3d round trip%n", tripsFor(0, Library::joinFetch));
        System.out.printf("entity graph                    : %3d round trip%n", tripsFor(0, Library::entityGraph));
        System.out.printf("DTO projection (counts only)    : %3d round trip%n",
                tripsFor(0, lib -> (int) lib.bookCounts().stream().mapToLong(c -> c.books()).sum()));
    }

    public static long insertTrips(int jdbcBatchSize, int books) {
        try (Library lib = new Library("insert" + jdbcBatchSize + "-" + System.nanoTime(), jdbcBatchSize, 0)) {
            lib.resetRoundTrips();
            lib.insertBooks(books);
            return lib.roundTrips();
        }
    }

    static void batching() {
        header("2. Insert 1,000 books (SEQUENCE ids, allocationSize 50)");
        System.out.printf("jdbc.batch_size=0  : %4d round trips%n", insertTrips(0, 1_000));
        System.out.printf("jdbc.batch_size=50 : %4d round trips (inserts + pooled sequence calls)%n", insertTrips(50, 1_000));
    }

    static void pool() throws Exception {
        header("3. Connection pool of 2, both connections held, a third request arrives");
        System.out.println("waited " + PoolExhaustion.waitOfOneTooMany(2, 250) + " ms, then SQLTransientConnectionException");
        System.out.println("Little's law: 800 queries/s x 5 ms held x 1.5 headroom = "
                + PoolExhaustion.connectionsNeeded(800, 5, 1.5) + " connections");
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
