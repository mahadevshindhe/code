package com.sysdesign.replication;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BinaryOperator;

/**
 * Multi-leader replication: two regions each accept writes locally and exchange them later
 * (MySQL Group Replication multi-primary, CouchDB, active-active setups). Concurrent writes to the
 * same key conflict, and a resolver decides what survives.
 */
public final class MultiLeader {

    /** A value with the wall-clock timestamp of its write and the region that wrote it. */
    public record Stamped(Set<String> items, long timestamp, String region) {
    }

    /** Last writer wins: keep the higher timestamp. Simple, and silently discards the other write. */
    public static final BinaryOperator<Stamped> LAST_WRITER_WINS =
            (a, b) -> a.timestamp() != b.timestamp() ? (a.timestamp() > b.timestamp() ? a : b)
                    : (a.region().compareTo(b.region()) >= 0 ? a : b); // deterministic tie-break

    /** Merge: for a shopping cart, union both sides (a CRDT-style resolution; removals need tombstones). */
    public static final BinaryOperator<Stamped> UNION = (a, b) -> {
        Set<String> all = new TreeSet<>(a.items());
        all.addAll(b.items());
        return new Stamped(all, Math.max(a.timestamp(), b.timestamp()), "merged");
    };

    private final Map<String, Map<String, Stamped>> regions = new HashMap<>();

    public MultiLeader(String... regionNames) {
        for (String r : regionNames) {
            regions.put(r, new HashMap<>());
        }
    }

    /** Local write: acknowledged immediately in its own region. */
    public void write(String region, String key, Set<String> items, long timestamp) {
        regions.get(region).put(key, new Stamped(Set.copyOf(items), timestamp, region));
    }

    public Set<String> read(String region, String key) {
        Stamped s = regions.get(region).get(key);
        return s == null ? Set.of() : s.items();
    }

    /** Exchange all writes between regions; conflicting keys go through the resolver. Returns conflicts seen. */
    public int sync(BinaryOperator<Stamped> resolver) {
        Map<String, Stamped> resolved = new HashMap<>();
        Set<String> conflicts = new HashSet<>();
        for (Map<String, Stamped> data : regions.values()) {
            data.forEach((k, v) -> {
                Stamped existing = resolved.get(k);
                if (existing != null && !existing.equals(v)) {
                    conflicts.add(k);
                }
                resolved.merge(k, v, resolver);
            });
        }
        regions.values().forEach(data -> data.putAll(resolved));
        return conflicts.size();
    }
}
