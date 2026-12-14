package com.sysdesign.redis;

import com.sysdesign.redis.cluster.Cluster;
import com.sysdesign.redis.cluster.ClusterClient;
import com.sysdesign.redis.cluster.Crc16;
import com.sysdesign.redis.patterns.FencedStorage;
import com.sysdesign.redis.patterns.RedisLock;
import com.sysdesign.redis.replication.ReplicatedRedis;
import com.sysdesign.redis.server.MiniRedis;
import com.sysdesign.redis.server.RedisConnection;
import com.sysdesign.redis.server.RedisException;
import com.sysdesign.redis.server.RespClient;
import com.sysdesign.redis.server.RespServer;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Runs every Redis scenario in order. */
public class RedisDemo {

    public static void main(String[] args) throws Exception {
        overTheWire();
        lock();
        cluster();
        replication();
    }

    static void overTheWire() throws Exception {
        try (RespServer server = new RespServer(new MiniRedis(Clock.systemUTC()), 0);
             RespClient redis = new RespClient(server.port())) {
            header("1. MiniRedis over TCP on port " + server.port() + " (RESP protocol: try redis-cli -p " + server.port() + ")");
            show(redis, "SET", "session:abc", "{\"user\":42}", "EX", "1800");
            show(redis, "GET", "session:abc");
            show(redis, "TTL", "session:abc");
            show(redis, "SET", "session:abc", "other", "NX");
            show(redis, "INCR", "page:views");
            show(redis, "INCR", "page:views");
            show(redis, "INCR", "session:abc");
            show(redis, "GET", "missing");

            header("2. Pipelining: 10,000 SETs on one connection");
            int n = 10_000;
            long t0 = System.nanoTime();
            for (int i = 0; i < n; i++) {
                redis.call("SET", "k" + i, "v");
            }
            long oneByOne = System.nanoTime() - t0;
            List<String[]> batch = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                batch.add(new String[]{"SET", "k" + i, "v"});
            }
            t0 = System.nanoTime();
            redis.pipeline(batch);
            long pipelined = System.nanoTime() - t0;
            System.out.printf("one round trip per command: %4d ms%npipelined:                  %4d ms  (%.0fx faster on loopback; the gap grows with real network latency)%n",
                    oneByOne / 1_000_000, pipelined / 1_000_000, (double) oneByOne / pipelined);
        }
    }

    static void show(RedisConnection redis, String... cmd) {
        String shown;
        try {
            Object reply = redis.call(cmd);
            shown = switch (reply) {
                case null -> "(nil)";
                case String s -> "\"" + s + "\"";
                case MiniRedis.Status st -> st.text();
                case Long n -> "(integer) " + n;
                default -> reply.toString();
            };
        } catch (RedisException e) {
            shown = "(error) " + e.getMessage();
        }
        System.out.printf("> %-48s %s%n", String.join(" ", cmd), shown);
    }

    /** Lock-expiry story: returns [A's late write accepted?, B's lock survived A's safe release?, lock taken by C after unsafe release?]. */
    public static boolean[] lockScenario(boolean print) {
        ManualClock clock = new ManualClock();
        MiniRedis redis = new MiniRedis(clock);
        RedisLock lockA = new RedisLock(redis.connect()), lockB = new RedisLock(redis.connect()), lockC = new RedisLock(redis.connect());
        FencedStorage storage = new FencedStorage();

        String tokenA = lockA.tryAcquire("invoice-42", Duration.ofSeconds(10));
        long fenceA = lockA.fencingToken("invoice-42");
        log(print, "A acquires the lock (TTL 10 s), fencing token %d; B tries too -> %s", fenceA,
                lockB.tryAcquire("invoice-42", Duration.ofSeconds(10)) == null ? "refused" : "granted?!");
        clock.advance(Duration.ofSeconds(15));
        log(print, "A stalls for 15 s (GC pause, slow disk): the lock expires while A still thinks it holds it");
        String tokenB = lockB.tryAcquire("invoice-42", Duration.ofSeconds(10));
        long fenceB = lockB.fencingToken("invoice-42");
        boolean bWrote = storage.write(fenceB, "B");
        log(print, "B acquires it (fencing token %d) and writes -> %s", fenceB, bWrote ? "accepted" : "rejected");
        boolean aWrote = storage.write(fenceA, "A (stale)");
        log(print, "A wakes up and writes with token %d -> %s", fenceA, aWrote ? "ACCEPTED (corruption)" : "rejected by the fencing check");
        boolean released = lockA.release("invoice-42", tokenA);
        boolean bStillHolds = tokenB != null && lockC.tryAcquire("invoice-42", Duration.ofSeconds(10)) == null;
        log(print, "A releases safely (token check) -> %s; B still holds the lock: %s", released ? "deleted" : "not its lock, nothing deleted", bStillHolds);
        lockA.unsafeRelease("invoice-42");
        boolean cGotIt = lockC.tryAcquire("invoice-42", Duration.ofSeconds(10)) != null;
        log(print, "if A had just run DEL: B's lock is gone and C acquires it while B is still working -> %s", cGotIt);
        return new boolean[]{aWrote, bStillHolds, cGotIt};
    }

    private static void log(boolean print, String fmt, Object... args) {
        if (print) {
            System.out.printf(fmt + "%n", args);
        }
    }

    static void lock() {
        header("3. Distributed lock with SET NX PX, token-checked release, and fencing tokens");
        lockScenario(true);
    }

    static void cluster() {
        header("4. Redis Cluster: 16,384 hash slots over 3 primaries");
        Cluster cluster = new Cluster(Clock.systemUTC(), "node-a", "node-b", "node-c");
        ClusterClient client = new ClusterClient(cluster);
        for (int i = 0; i < 30_000; i++) {
            client.call("SET", "user:" + i, "x");
        }
        System.out.println("30,000 keys -> " + cluster.keysPerNode() + ", redirects: " + client.redirects());
        System.out.printf("slot(\"user:42\")=%d   slot(\"{user:42}:cart\")=%d   slot(\"{user:42}:profile\")=%d%n",
                Crc16.slot("user:42"), Crc16.slot("{user:42}:cart"), Crc16.slot("{user:42}:profile"));
        client.call("SET", "{user:42}:cart", "3 items");
        client.call("SET", "{user:42}:profile", "Ada");
        System.out.println("MGET {user:42}:cart {user:42}:profile -> " + client.call("MGET", "{user:42}:cart", "{user:42}:profile"));
        try {
            client.call("MGET", "user:1", "user:2");
        } catch (RedisException e) {
            System.out.println("MGET user:1 user:2 -> (error) " + e.getMessage());
        }
        int slot = Crc16.slot("user:42");
        String from = cluster.ownerOf(slot);
        String to = from.equals("node-c") ? "node-a" : "node-c";
        int moved = cluster.migrateSlot(slot, to);
        System.out.printf("reshard slot %d (%d keys) from %s to %s; the client's cached table is now stale%n", slot, moved, from, to);
        int before = client.redirects();
        System.out.println("GET user:42 -> " + client.call("GET", "user:42") + " after " + (client.redirects() - before) + " MOVED redirect");
        before = client.redirects();
        client.call("GET", "user:42");
        System.out.println("GET user:42 again -> " + (client.redirects() - before) + " redirects (table updated)");
    }

    /** 1,000 INCRs with the replica 50 writes behind (or waiting for it each time), then failover. Returns [lost writes, counter after failover]. */
    public static long[] failover(boolean waitEachWrite) {
        ReplicatedRedis redis = new ReplicatedRedis(Clock.systemUTC());
        for (int i = 0; i < 1000; i++) {
            redis.write("INCR", "orders:count");
            if (waitEachWrite) {
                redis.waitForReplica();
            } else if (redis.lag() > 50) {
                redis.replicate(1);
            }
        }
        int lost = redis.failover();
        return new long[]{lost, Long.parseLong((String) redis.read("GET", "orders:count"))};
    }

    static void replication() {
        header("5. Async replication: 1,000 acknowledged INCRs, then the primary dies and the replica is promoted");
        long[] async = failover(false);
        long[] waited = failover(true);
        System.out.printf("async (replica 50 writes behind) -> %d acknowledged writes lost, counter = %d%n", async[0], async[1]);
        System.out.printf("WAIT 1 after every write          -> %d lost, counter = %d (each write now waits for the replica)%n", waited[0], waited[1]);
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
