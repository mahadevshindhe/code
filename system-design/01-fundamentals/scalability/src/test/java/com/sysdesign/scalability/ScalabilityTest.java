package com.sysdesign.scalability;

import com.sysdesign.scalability.async.LoadLevelingQueue;
import com.sysdesign.scalability.autoscaling.TargetTrackingAutoscaler;
import com.sysdesign.scalability.caching.CacheAsideRepository;
import com.sysdesign.scalability.horizontal.HorizontalScalingSimulator;
import com.sysdesign.scalability.laws.ScalabilityLaws;
import com.sysdesign.scalability.replication.ReadWriteRouter;
import com.sysdesign.scalability.replication.ReplicatedDatabase;
import com.sysdesign.scalability.sharding.ModuloShardRouter;
import com.sysdesign.scalability.stateless.AppInstance;
import com.sysdesign.scalability.stateless.RoundRobinLoadBalancer;
import com.sysdesign.scalability.stateless.SessionStore;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class ScalabilityTest {

    @Test
    void localSessionsBreakBehindLoadBalancer_sharedSessionsWork() {
        var stateful = new RoundRobinLoadBalancer<>(List.of(
                new AppInstance("a", SessionStore.local()), new AppInstance("b", SessionStore.local())));
        String sid = stateful.next().login("alice");
        assertTrue(stateful.next().profile(sid).contains("401"));

        var shared = new ConcurrentHashMap<String, String>();
        var stateless = new RoundRobinLoadBalancer<>(List.of(
                new AppInstance("a", SessionStore.shared(shared)), new AppInstance("b", SessionStore.shared(shared))));
        sid = stateless.next().login("alice");
        assertEquals("b served profile of alice", stateless.next().profile(sid));
    }

    @Test
    void roundRobinCyclesThroughTargets() {
        var lb = new RoundRobinLoadBalancer<>(List.of("x", "y", "z"));
        assertEquals(List.of("x", "y", "z", "x"), IntStream.range(0, 4).mapToObj(i -> lb.next()).toList());
        assertThrows(IllegalArgumentException.class, () -> new RoundRobinLoadBalancer<>(List.of()));
    }

    @Test
    void moreInstancesGiveMoreThroughput_untilSharedDbIsTheBottleneck() throws Exception {
        var unlimited = new HorizontalScalingSimulator(2, Duration.ofMillis(10), Integer.MAX_VALUE);
        double one = unlimited.run(1, 80).throughputPerSec();
        double four = unlimited.run(4, 80).throughputPerSec();
        assertTrue(four > one * 2.5, "4 instances should be well over 2.5x of 1: " + one + " vs " + four);

        var dbBound = new HorizontalScalingSimulator(2, Duration.ofMillis(10), 2);
        double dbOne = dbBound.run(1, 80).throughputPerSec();
        double dbFour = dbBound.run(4, 80).throughputPerSec();
        assertTrue(dbFour < dbOne * 1.5, "DB pool of 2 caps throughput: " + dbOne + " vs " + dbFour);
    }

    @Test
    void amdahlIsCappedByTheSerialFraction() {
        assertEquals(1.0, ScalabilityLaws.amdahlSpeedup(0.05, 1), 1e-9);
        assertEquals(1 / (0.05 + 0.95 / 8), ScalabilityLaws.amdahlSpeedup(0.05, 8), 1e-9);
        assertTrue(ScalabilityLaws.amdahlSpeedup(0.05, 1_000_000) < 20);
        assertEquals(8.0, ScalabilityLaws.amdahlSpeedup(0, 8), 1e-9);
    }

    @Test
    void uslThroughputDropsAfterThePeak() {
        int peak = ScalabilityLaws.uslPeakNodes(0.05, 0.001);
        assertEquals(30, peak); // sqrt(0.95 / 0.001) = 30.8
        assertTrue(ScalabilityLaws.uslCapacity(0.05, 0.001, peak) > ScalabilityLaws.uslCapacity(0.05, 0.001, 100));
        assertEquals(Integer.MAX_VALUE, ScalabilityLaws.uslPeakNodes(0.05, 0));
        assertThrows(IllegalArgumentException.class, () -> ScalabilityLaws.uslCapacity(1.5, 0, 2));
    }

    @Test
    void replicaReadsAreStaleUntilReplicated_stickyWindowGivesReadYourWrites() {
        var clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        var db = new ReplicatedDatabase(2);

        var naive = new ReadWriteRouter(db, Duration.ZERO, clock);
        naive.write("bob", "k", "v1");
        assertTrue(naive.read("bob", "k").isEmpty(), "replica has not received the write yet");

        var sticky = new ReadWriteRouter(db, Duration.ofSeconds(5), clock);
        sticky.write("bob", "k", "v2");
        assertEquals("v2", sticky.read("bob", "k").orElseThrow());
        assertTrue(sticky.read("carol", "k").isEmpty(), "other users still read the stale replica");

        clock.advance(Duration.ofSeconds(6));
        db.replicate();
        assertEquals("v2", sticky.read("bob", "k").orElseThrow(), "after the window bob reads a replica again");
    }

    @Test
    void moduloShardingIsEvenButReshardingMovesMostKeys() {
        List<String> keys = IntStream.range(0, 10_000).mapToObj(i -> "user-" + i).toList();
        var four = new ModuloShardRouter(4);
        int[] counts = new int[4];
        keys.forEach(k -> counts[four.shardFor(k)]++);
        for (int c : counts) assertTrue(c > 2_000 && c < 3_000, "uneven shard: " + c);

        long moved = ModuloShardRouter.keysMoved(keys, four, new ModuloShardRouter(5));
        assertTrue(moved > keys.size() * 0.7, "expected most keys to move, moved " + moved);
        assertThrows(IllegalArgumentException.class, () -> new ModuloShardRouter(0));
    }

    @Test
    void cacheAsideServesRepeatReadsFromCacheAndInvalidatesOnWrite() {
        var store = new ConcurrentHashMap<>(java.util.Map.of(1, "old"));
        var repo = new CacheAsideRepository<Integer, String>(store::get);
        repo.get(1);
        repo.get(1);
        repo.get(1);
        assertEquals(1, repo.dbCalls());
        assertEquals(2.0 / 3, repo.hitRatio(), 1e-9);

        repo.update(1, "new", store::put);
        assertEquals("new", repo.get(1));
        assertEquals(2, repo.dbCalls());
        assertNull(repo.get(99), "misses are not cached as null");
    }

    @Test
    void boundedQueueRejectsWhenFullAndDrainsOnClose() throws Exception {
        var release = new CountDownLatch(1);
        LoadLevelingQueue<Integer> queue = new LoadLevelingQueue<>(5, 1, t -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        int accepted = 0;
        for (int i = 0; i < 20; i++) if (queue.submit(i)) accepted++;
        assertTrue(accepted <= 6, "1 in progress + 5 queued at most, got " + accepted);
        assertEquals(20 - accepted, queue.rejected());

        release.countDown();
        queue.close();
        assertEquals(accepted, queue.processed());
    }

    @Test
    void autoscalerScalesOutImmediatelyAndInAfterCooldown() {
        var s = new TargetTrackingAutoscaler(2, 10, 0.5, Duration.ofMinutes(5), 0.1, 4);
        Instant t0 = Instant.parse("2026-01-01T00:00:00Z");

        assertEquals(4, s.evaluate(0.52, t0), "within tolerance: no change");
        assertEquals(8, s.evaluate(1.0, t0), "ceil(4 * 1.0 / 0.5) = 8");
        assertEquals(10, s.evaluate(1.0, t0), "clamped to max");
        assertEquals(4, s.evaluate(0.2, t0.plusSeconds(60)), "ceil(10 * 0.2 / 0.5) = 4");
        assertEquals(4, s.evaluate(0.1, t0.plusSeconds(120)), "still in cooldown");
        assertEquals(2, s.evaluate(0.1, t0.plusSeconds(60 + 300)), "cooldown over, clamped to min");
    }

    /** Test clock that only moves when told to. */
    static final class MutableClock extends Clock {
        private Instant now;
        MutableClock(Instant start) { this.now = start; }
        void advance(Duration d) { now = now.plus(d); }
        @Override public Instant instant() { return now; }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
    }
}
