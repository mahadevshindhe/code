package com.sysdesign.redis;

import com.sysdesign.redis.cluster.Cluster;
import com.sysdesign.redis.cluster.ClusterClient;
import com.sysdesign.redis.cluster.Crc16;
import com.sysdesign.redis.server.MiniRedis;
import com.sysdesign.redis.server.RedisConnection;
import com.sysdesign.redis.server.RedisException;
import com.sysdesign.redis.server.RespClient;
import com.sysdesign.redis.server.RespServer;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RedisTest {

    private final ManualClock clock = new ManualClock();
    private final MiniRedis redis = new MiniRedis(clock);
    private final RedisConnection c = redis.connect();

    @Test
    void stringsTtlAndConditionalSet() {
        assertEquals(MiniRedis.OK, c.call("SET", "k", "v", "PX", "1500"));
        assertNull(c.call("SET", "k", "other", "NX"));
        assertEquals(MiniRedis.OK, c.call("SET", "k", "v2", "XX", "PX", "1500"));
        assertNull(c.call("SET", "nope", "v", "XX"));
        assertEquals(2L, c.call("TTL", "k"));
        assertEquals(-2L, c.call("TTL", "nope"));
        clock.advance(Duration.ofMillis(1500));
        assertNull(c.call("GET", "k"), "expired");
        c.call("SET", "p", "v");
        assertEquals(-1L, c.call("TTL", "p"));
        assertEquals(1L, c.call("DEL", "p", "missing"));
        assertEquals(0L, c.call("EXISTS", "p"));
    }

    @Test
    void incrAndErrors() {
        assertEquals(1L, c.call("INCR", "n"));
        assertEquals(2L, c.call("INCR", "n"));
        c.call("SET", "s", "abc");
        assertThrows(RedisException.class, () -> c.call("INCR", "s"));
        c.call("SET", "max", Long.toString(Long.MAX_VALUE));
        assertThrows(RedisException.class, () -> c.call("INCR", "max"));
        assertTrue(assertThrows(RedisException.class, () -> c.call("GET")).getMessage().contains("wrong number of arguments"));
        assertThrows(RedisException.class, () -> c.call("SET", "k", "v", "EX", "0"));
        assertThrows(RedisException.class, () -> c.call("SET", "k", "v", "EX"));
        assertThrows(RedisException.class, () -> c.call("FLUSHALL"));
    }

    @Test
    void watchAbortsTheTransactionWhenAKeyChanges() {
        RedisConnection other = redis.connect();
        c.call("SET", "balance", "100");
        c.call("WATCH", "balance");
        c.call("MULTI");
        assertEquals("QUEUED", ((MiniRedis.Status) c.call("SET", "balance", "90")).text());
        other.call("SET", "balance", "50");
        assertNull(c.call("EXEC"), "aborted");
        assertEquals("50", c.call("GET", "balance"));

        c.call("WATCH", "balance");
        c.call("MULTI");
        c.call("INCR", "balance");
        assertEquals(List.of(51L), c.call("EXEC"));
        assertThrows(RedisException.class, () -> c.call("EXEC"));
    }

    @Test
    void respOverTcpIncludingPipelinesAndUnicode() throws Exception {
        try (RespServer server = new RespServer(new MiniRedis(Clock.systemUTC()), 0);
             RespClient client = new RespClient(server.port())) {
            assertEquals("PONG", ((MiniRedis.Status) client.call("PING")).text());
            client.call("SET", "greeting", "héllo wörld ✓");
            assertEquals("héllo wörld ✓", client.call("GET", "greeting"));
            assertEquals(java.util.Arrays.asList("héllo wörld ✓", null), client.call("MGET", "greeting", "none"));
            List<Object> replies = client.pipeline(List.of(
                    new String[]{"INCR", "n"}, new String[]{"INCR", "greeting"}, new String[]{"INCR", "n"}));
            assertEquals(1L, replies.get(0));
            assertInstanceOf(RedisException.class, replies.get(1));
            assertEquals(2L, replies.get(2));
            assertThrows(RedisException.class, () -> client.call("NOPE"));
            assertEquals(3L, client.call("INCR", "n"), "connection still usable after errors");
        }
    }

    @Test
    void crc16AndHashTags() {
        assertEquals(0x31C3, Crc16.crc16("123456789".getBytes(StandardCharsets.US_ASCII)), "reference vector from the Redis Cluster spec");
        assertEquals(Crc16.slot("user:1000"), Crc16.slot("{user:1000}.following"));
        assertEquals(Crc16.slot("foo{}{bar}"), Crc16.crc16("foo{}{bar}".getBytes(StandardCharsets.UTF_8)) % 16384, "empty tag: whole key");
        assertEquals(Crc16.slot("{bar"), Crc16.slot("foo{{bar}}zap"), "first { to first }");
    }

    @Test
    void clusterRoutesRedirectsAndRejectsCrossSlot() {
        Cluster cluster = new Cluster(clock, "a", "b", "c");
        ClusterClient client = new ClusterClient(cluster);
        for (int i = 0; i < 3000; i++) {
            client.call("SET", "key:" + i, "v" + i);
        }
        cluster.keysPerNode().values().forEach(n -> assertEquals(1000, n, 100));
        assertEquals(0, client.redirects());
        assertThrows(RedisException.class, () -> client.call("MGET", "key:1", "key:2"));
        int slot = Crc16.slot("key:7");
        String to = cluster.ownerOf(slot).equals("a") ? "b" : "a";
        cluster.migrateSlot(slot, to);
        assertEquals("v7", client.call("GET", "key:7"));
        assertEquals(1, client.redirects());
        assertTrue(assertThrows(RedisException.class,
                () -> cluster.connect(to.equals("a") ? "b" : "a").call("GET", "key:7")).getMessage().startsWith("MOVED " + slot + " " + to));
    }

    @Test
    void lockNeedsTokenCheckedReleaseAndFencing() {
        boolean[] r = RedisDemo.lockScenario(false);
        assertFalse(r[0], "stale holder's write is fenced off");
        assertTrue(r[1], "safe release leaves the new owner's lock alone");
        assertTrue(r[2], "unsafe DEL lets a third client in");
    }

    @Test
    void asyncReplicationLosesAcknowledgedWritesOnFailover() {
        assertArrayEquals(new long[]{50, 950}, RedisDemo.failover(false));
        assertArrayEquals(new long[]{0, 1000}, RedisDemo.failover(true));
    }
}
