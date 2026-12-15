package com.sysdesign.jpa;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JpaPerformanceTest {

    @Test
    void lazyLoopIsNPlusOne() {
        assertEquals(101, JpaPerformanceDemo.tripsFor(0, Library::lazyLoop), "1 for authors + 1 per author");
    }

    @Test
    void batchFetchingCollapsesTheNQueries() {
        long trips = JpaPerformanceDemo.tripsFor(25, Library::lazyLoop);
        assertTrue(trips <= 6, "1 + 100/25 expected, got " + trips);
    }

    @Test
    void joinFetchAndEntityGraphUseOneQuery() {
        assertEquals(1, JpaPerformanceDemo.tripsFor(0, Library::joinFetch));
        assertEquals(1, JpaPerformanceDemo.tripsFor(0, Library::entityGraph));
    }

    @Test
    void dtoProjectionReturnsCountsInOneQuery() {
        try (Library lib = new Library("dto", 50, 0)) {
            lib.seed(3, 2);
            lib.resetRoundTrips();
            List<AuthorBookCount> counts = lib.bookCounts();
            assertEquals(List.of(new AuthorBookCount("author-0", 2L), new AuthorBookCount("author-1", 2L),
                    new AuthorBookCount("author-2", 2L)), counts);
            assertEquals(1, lib.roundTrips());
        }
    }

    @Test
    void jdbcBatchingCutsInsertRoundTrips() {
        long unbatched = JpaPerformanceDemo.insertTrips(0, 1_000);
        long batched = JpaPerformanceDemo.insertTrips(50, 1_000);
        assertTrue(unbatched > 1_000, "one INSERT per row: " + unbatched);
        assertTrue(batched < 100, "about 20 batches + about 20 sequence calls: " + batched);
    }

    @Test
    void exhaustedPoolFailsAfterConnectionTimeout() throws Exception {
        long waited = PoolExhaustion.waitOfOneTooMany(2, 250);
        assertTrue(waited >= 200, "waited " + waited + " ms");
    }

    @Test
    void littlesLawSizing() {
        assertEquals(6, PoolExhaustion.connectionsNeeded(800, 5, 1.5));
    }
}
