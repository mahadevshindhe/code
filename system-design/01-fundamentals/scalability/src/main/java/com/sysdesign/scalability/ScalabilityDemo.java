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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/** Runs every scalability scenario in order. See the topic README for how to run it. */
public class ScalabilityDemo {

    public static void main(String[] args) throws Exception {
        statefulVsStateless();
        horizontalScaling();
        scalabilityLaws();
        readReplicas();
        sharding();
        caching();
        loadLeveling();
        autoscaling();
    }

    static void statefulVsStateless() {
        header("1. Stateful vs stateless instances behind a load balancer");

        var statefulLb = new RoundRobinLoadBalancer<>(List.of(
                new AppInstance("app-1", SessionStore.local()),
                new AppInstance("app-2", SessionStore.local())));
        String sid = statefulLb.next().login("alice");
        System.out.println("Stateful : " + statefulLb.next().profile(sid));

        var redis = new ConcurrentHashMap<String, String>();
        var statelessLb = new RoundRobinLoadBalancer<>(List.of(
                new AppInstance("app-1", SessionStore.shared(redis)),
                new AppInstance("app-2", SessionStore.shared(redis))));
        sid = statelessLb.next().login("alice");
        System.out.println("Stateless: " + statelessLb.next().profile(sid));
    }

    static void horizontalScaling() throws Exception {
        header("2. Horizontal scaling: 4 threads per instance, 20 ms per request, 400 requests");
        var unlimitedDb = new HorizontalScalingSimulator(4, Duration.ofMillis(20), Integer.MAX_VALUE);
        var smallDb = new HorizontalScalingSimulator(4, Duration.ofMillis(20), 8);
        System.out.println("instances | throughput (unlimited DB) | throughput (DB pool = 8)");
        for (int n : new int[]{1, 2, 4, 8}) {
            var a = unlimitedDb.run(n, 400);
            var b = smallDb.run(n, 400);
            System.out.printf("%9d | %17.0f req/s | %15.0f req/s%n", n, a.throughputPerSec(), b.throughputPerSec());
        }
        System.out.println("-> With a shared DB pool of 8, throughput stops growing after 2 instances: the DB is the bottleneck.");
    }

    static void scalabilityLaws() {
        header("3. Amdahl's Law and the Universal Scalability Law");
        System.out.println("   n | Amdahl (5% serial) | USL (a=0.05, b=0.001)");
        for (int n : new int[]{1, 2, 4, 8, 16, 32, 64, 128}) {
            System.out.printf("%4d | %18.2f | %20.2f%n", n,
                    ScalabilityLaws.amdahlSpeedup(0.05, n), ScalabilityLaws.uslCapacity(0.05, 0.001, n));
        }
        System.out.println("-> USL peaks at n = " + ScalabilityLaws.uslPeakNodes(0.05, 0.001)
                + "; adding nodes after that LOWERS throughput.");
    }

    static void readReplicas() {
        header("4. Read replicas and replication lag");
        var db = new ReplicatedDatabase(2);

        var naive = new ReadWriteRouter(db, Duration.ZERO, Clock.systemUTC());
        naive.write("bob", "bob:email", "bob@new.example");
        System.out.println("Without read-your-writes: " + naive.read("bob", "bob:email").orElse("<stale: not replicated yet>"));

        var sticky = new ReadWriteRouter(db, Duration.ofSeconds(5), Clock.systemUTC());
        sticky.write("bob", "bob:email", "bob@newer.example");
        System.out.println("With read-your-writes   : " + sticky.read("bob", "bob:email").orElseThrow());
        db.replicate();
        System.out.println("Other user, after replication: " + sticky.read("carol", "bob:email").orElseThrow());
    }

    static void sharding() {
        header("5. Sharding with hash % N, and the cost of resharding");
        List<String> keys = IntStream.range(0, 100_000).mapToObj(i -> "user-" + i).toList();
        var four = new ModuloShardRouter(4);
        int[] perShard = new int[4];
        keys.forEach(k -> perShard[four.shardFor(k)]++);
        System.out.println("Keys per shard with 4 shards: " + java.util.Arrays.toString(perShard));
        long moved = ModuloShardRouter.keysMoved(keys, four, new ModuloShardRouter(5));
        System.out.printf("Going from 4 to 5 shards moves %d of %d keys (%.0f%%)%n", moved, keys.size(), moved * 100.0 / keys.size());
        System.out.println("-> Consistent hashing (Module 03) moves only about 1/N of the keys.");
    }

    static void caching() {
        header("6. Cache-aside in front of a database");
        var repo = new CacheAsideRepository<Integer, String>(id -> "product-" + id);
        // 10,000 reads over 100 hot products: typical skewed read traffic
        IntStream.range(0, 10_000).forEach(i -> repo.get(i % 100));
        System.out.printf("Reads: 10000, DB calls: %d, hit ratio: %.1f%%%n", repo.dbCalls(), repo.hitRatio() * 100);
    }

    static void loadLeveling() throws Exception {
        header("7. Queue-based load leveling with backpressure");
        try (var queue = new LoadLevelingQueue<Integer>(50, 4, task -> sleep(5))) {
            int accepted = 0;
            for (int i = 0; i < 500; i++) if (queue.submit(i)) accepted++; // a burst of 500 in a few ms
            System.out.println("Burst of 500: accepted " + accepted + ", rejected " + queue.rejected()
                    + " (callers get 429 and retry later)");
        }
    }

    static void autoscaling() {
        header("8. Target-tracking autoscaling (target 60% CPU, min 2, max 10)");
        var scaler = new TargetTrackingAutoscaler(2, 10, 0.60, Duration.ofMinutes(5), 0.10, 2);
        Instant t = Instant.parse("2026-01-01T09:00:00Z");
        double[] cpu = {0.55, 0.90, 0.95, 0.70, 0.30, 0.25, 0.20};
        for (int i = 0; i < cpu.length; i++) {
            Instant now = t.plus(Duration.ofMinutes(i * 2L));
            System.out.printf("t=+%2d min cpu=%3.0f%% -> %d instances%n", i * 2, cpu[i] * 100, scaler.evaluate(cpu[i], now));
        }
        System.out.println("-> Scales out at once, scales in at most once per 5-minute cooldown.");
    }

    private static void header(String title) {
        System.out.println("\n=== " + title + " ===");
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
