package com.sysdesign.cap.cluster;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** One replica. Stores each key with the version it was written at. */
public class Node {

    /** A value plus the version used to decide which write is newer. */
    public record Versioned(String value, long version, String writtenVia) {
        public boolean newerThan(Versioned other) {
            if (other == null) return true;
            if (version != other.version) return version > other.version;
            return writtenVia.compareTo(other.writtenVia) > 0; // deterministic tie-break
        }
    }

    private final String id;
    private final Map<String, Versioned> data = new ConcurrentHashMap<>();

    Node(String id) { this.id = id; }

    public String id() { return id; }

    public Optional<Versioned> get(String key) { return Optional.ofNullable(data.get(key)); }

    /** Applies the write only if it is newer than what the node has (last-write-wins). */
    public void apply(String key, Versioned v) {
        data.merge(key, v, (old, incoming) -> incoming.newerThan(old) ? incoming : old);
    }

    public Map<String, Versioned> snapshot() { return Map.copyOf(data); }
}
