package com.sysdesign.redis.replication;

import com.sysdesign.redis.server.MiniRedis;
import com.sysdesign.redis.server.RedisConnection;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

/**
 * A primary and one replica with Redis-style asynchronous replication: the primary acknowledges a
 * write, then streams it to the replica. If the primary dies, everything still in the stream is
 * lost, even though clients were told "OK". WAIT narrows the window but is not a consensus protocol.
 */
public final class ReplicatedRedis {

    private MiniRedis primary;
    private MiniRedis replica;
    private final Queue<List<String>> stream = new ArrayDeque<>();
    private RedisConnection primaryConn;

    public ReplicatedRedis(Clock clock) {
        primary = new MiniRedis(clock);
        replica = new MiniRedis(clock);
        primary.onWrite(stream::add);
        primaryConn = primary.connect();
    }

    public Object write(String... args) {
        return primaryConn.call(args);
    }

    /** The replica catches up on up to n commands (replication lag drains over time). */
    public void replicate(int n) {
        RedisConnection r = replica.connect();
        for (int i = 0; i < n && !stream.isEmpty(); i++) {
            r.call(stream.poll().toArray(String[]::new));
        }
    }

    /** WAIT 1 0: block until the replica has every write so far. */
    public void waitForReplica() {
        replicate(Integer.MAX_VALUE);
    }

    /** The primary dies and the replica is promoted (Sentinel or Cluster failover). Returns the acknowledged writes lost. */
    public int failover() {
        int lost = stream.size();
        stream.clear();
        primary = replica;
        replica = null;
        primaryConn = primary.connect();
        return lost;
    }

    public Object read(String... args) {
        return primaryConn.call(args);
    }

    public int lag() {
        return stream.size();
    }
}
