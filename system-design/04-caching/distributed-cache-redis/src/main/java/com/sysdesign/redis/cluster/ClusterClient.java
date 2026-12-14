package com.sysdesign.redis.cluster;

import com.sysdesign.redis.server.MiniRedis;
import com.sysdesign.redis.server.RedisConnection;
import com.sysdesign.redis.server.RedisException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A "smart" cluster client (Lettuce, Jedis Cluster, Redisson): caches the slot table, sends each
 * command straight to the owning node, and on MOVED updates its table and retries.
 */
public final class ClusterClient {

    private final Cluster cluster;
    private final String[] slots;
    private final Map<String, RedisConnection> connections = new HashMap<>();
    private int redirects;

    public ClusterClient(Cluster cluster) {
        this.cluster = cluster;
        this.slots = cluster.slotTable();
    }

    public Object call(String... args) {
        List<String> keys = MiniRedis.keysOf(List.of(args));
        String node = keys.isEmpty() ? slots[0] : slots[Crc16.slot(keys.getFirst())];
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                return connections.computeIfAbsent(node, cluster::connect).call(args);
            } catch (RedisException e) {
                if (!e.getMessage().startsWith("MOVED ")) {
                    throw e;
                }
                String[] parts = e.getMessage().split(" ");
                slots[Integer.parseInt(parts[1])] = parts[2]; // learn the new owner
                node = parts[2];
                redirects++;
            }
        }
        throw new RedisException("too many redirects");
    }

    public int redirects() {
        return redirects;
    }
}
