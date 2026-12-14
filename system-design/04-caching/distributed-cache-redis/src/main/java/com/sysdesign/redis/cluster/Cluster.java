package com.sysdesign.redis.cluster;

import com.sysdesign.redis.server.MiniRedis;
import com.sysdesign.redis.server.RedisConnection;
import com.sysdesign.redis.server.RedisException;

import java.time.Clock;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Redis Cluster in one JVM: 16,384 hash slots split across primaries. A node only serves keys in
 * the slots it owns; anything else gets "MOVED slot node", and multi-key commands must stay in one
 * slot or they fail with CROSSSLOT.
 */
public final class Cluster {

    private final Map<String, MiniRedis> nodes = new LinkedHashMap<>();
    private final String[] owner = new String[Crc16.SLOTS];

    /** Splits the slots evenly across the named nodes, as redis-cli --cluster create does. */
    public Cluster(Clock clock, String... names) {
        for (int i = 0; i < names.length; i++) {
            nodes.put(names[i], new MiniRedis(clock));
            int from = i * Crc16.SLOTS / names.length, to = (i + 1) * Crc16.SLOTS / names.length;
            Arrays.fill(owner, from, to, names[i]);
        }
    }

    /** A connection to one node; it enforces slot ownership like a real cluster node. */
    public RedisConnection connect(String node) {
        RedisConnection raw = nodes.get(node).connect();
        return args -> {
            List<String> keys = MiniRedis.keysOf(List.of(args));
            if (!keys.isEmpty()) {
                int slot = Crc16.slot(keys.getFirst());
                if (keys.stream().anyMatch(k -> Crc16.slot(k) != slot)) {
                    throw new RedisException("CROSSSLOT Keys in request don't hash to the same slot");
                }
                String o = ownerOf(slot);
                if (!o.equals(node)) {
                    throw new RedisException("MOVED " + slot + " " + o);
                }
            }
            return raw.call(args);
        };
    }

    public synchronized String ownerOf(int slot) {
        return owner[slot];
    }

    /** CLUSTER SLOTS: what a client downloads at startup and after a MOVED. */
    public synchronized String[] slotTable() {
        return owner.clone();
    }

    /**
     * Resharding one slot: copy its keys to the target and flip ownership.
     * shortcut: atomic flip with no ASK/IMPORTING phase and no TTL copy; real migration moves keys one by one while serving traffic.
     */
    public synchronized int migrateSlot(int slot, String target) {
        MiniRedis from = nodes.get(owner[slot]);
        RedisConnection src = from.connect(), dst = nodes.get(target).connect();
        int moved = 0;
        for (String key : from.keys()) {
            if (Crc16.slot(key) == slot) {
                dst.call("SET", key, (String) src.call("GET", key));
                src.call("DEL", key);
                moved++;
            }
        }
        owner[slot] = target;
        return moved;
    }

    public Map<String, Integer> keysPerNode() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        nodes.forEach((name, n) -> counts.put(name, n.dbSize()));
        return counts;
    }
}
