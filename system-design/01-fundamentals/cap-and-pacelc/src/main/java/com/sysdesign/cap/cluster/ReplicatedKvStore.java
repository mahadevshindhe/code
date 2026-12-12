package com.sysdesign.cap.cluster;

import com.sysdesign.cap.cluster.Node.Versioned;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A key-value store replicated to every node of a {@link Cluster}.
 * The client sends each request to a coordinator node, which talks to the nodes it can reach.
 *
 * <ul>
 *   <li><b>CP</b>: a request needs a majority of nodes. On the minority side of a partition
 *       it fails with {@link UnavailableException}. Consistency is kept, availability is lost.
 *       (ZooKeeper, etcd, HBase, MongoDB with majority concerns.)</li>
 *   <li><b>AP</b>: a request succeeds using whatever nodes are reachable. Both sides keep
 *       serving, so they diverge; {@link #antiEntropy()} reconciles them after the partition
 *       heals, and last-write-wins silently drops one side's write.
 *       (Cassandra/DynamoDB at consistency ONE, Couchbase, DNS.)</li>
 * </ul>
 */
public class ReplicatedKvStore {

    public enum Mode { CP, AP }

    public static class UnavailableException extends RuntimeException {
        public UnavailableException(String message) { super(message); }
    }

    private final Cluster cluster;
    private final Mode mode;
    // shortcut: one global counter as the version clock; real systems use timestamps or hybrid logical clocks (Module 07)
    private final AtomicLong clock = new AtomicLong();

    public ReplicatedKvStore(Cluster cluster, Mode mode) {
        this.cluster = cluster;
        this.mode = mode;
    }

    public void put(String coordinator, String key, String value) {
        List<Node> targets = reachableOrFail(coordinator);
        Versioned v = new Versioned(value, clock.incrementAndGet(), coordinator);
        targets.forEach(n -> n.apply(key, v));
    }

    public Optional<String> get(String coordinator, String key) {
        return reachableOrFail(coordinator).stream()
                .map(n -> n.get(key))
                .flatMap(Optional::stream)
                .max(Comparator.comparingLong(Versioned::version).thenComparing(Versioned::writtenVia))
                .map(Versioned::value);
    }

    /**
     * After a partition heals, nodes exchange data and keep the newest version of each key
     * (Cassandra repair / read repair, Dynamo-style anti-entropy).
     */
    public void antiEntropy() {
        if (cluster.isPartitioned()) throw new IllegalStateException("heal the partition first");
        for (Node from : cluster.nodes()) {
            from.snapshot().forEach((key, v) -> cluster.nodes().forEach(to -> to.apply(key, v)));
        }
    }

    private List<Node> reachableOrFail(String coordinator) {
        List<Node> reachable = cluster.reachableFrom(coordinator);
        int majority = cluster.size() / 2 + 1;
        if (mode == Mode.CP && reachable.size() < majority) {
            throw new UnavailableException("%s reaches %d of %d nodes; majority is %d"
                    .formatted(coordinator, reachable.size(), cluster.size(), majority));
        }
        return reachable;
    }
}
