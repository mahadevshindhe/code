package com.sysdesign.cap;

import com.sysdesign.cap.cluster.Cluster;
import com.sysdesign.cap.cluster.ReplicatedKvStore;
import com.sysdesign.cap.cluster.ReplicatedKvStore.Mode;
import com.sysdesign.cap.pacelc.ReplicationLatencyModel;
import com.sysdesign.cap.quorum.QuorumConfig;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/** Runs every CAP / PACELC scenario in order. */
public class CapDemo {

    public static void main(String[] args) {
        cpDuringPartition();
        apDuringPartition();
        quorums();
        pacelcLatency();
    }

    static void cpDuringPartition() {
        header("1. CP system during a partition (5 nodes: {n1,n2} | {n3,n4,n5})");
        var cluster = new Cluster("n1", "n2", "n3", "n4", "n5");
        var store = new ReplicatedKvStore(cluster, Mode.CP);
        store.put("n1", "stock:sku-1", "10");

        cluster.partition(Set.of("n1", "n2"));
        try {
            store.put("n1", "stock:sku-1", "9");
        } catch (ReplicatedKvStore.UnavailableException e) {
            System.out.println("Minority side write -> ERROR: " + e.getMessage());
        }
        store.put("n3", "stock:sku-1", "8");
        System.out.println("Majority side write -> OK, read on n4 = " + store.get("n4", "stock:sku-1").orElseThrow());

        cluster.heal();
        System.out.println("After heal, read on n1 = " + store.get("n1", "stock:sku-1").orElseThrow()
                + " (never saw a conflicting value)");
    }

    static void apDuringPartition() {
        header("2. AP system during a partition (same split)");
        var cluster = new Cluster("n1", "n2", "n3", "n4", "n5");
        var store = new ReplicatedKvStore(cluster, Mode.AP);
        store.put("n1", "cart:alice", "[book]");

        cluster.partition(Set.of("n1", "n2"));
        store.put("n1", "cart:alice", "[book, pen]");
        store.put("n3", "cart:alice", "[book, lamp]");
        System.out.println("Both sides accept writes. n1 sees " + store.get("n1", "cart:alice").orElseThrow()
                + ", n4 sees " + store.get("n4", "cart:alice").orElseThrow());

        cluster.heal();
        store.antiEntropy();
        System.out.println("After heal + anti-entropy (last-write-wins): " + store.get("n1", "cart:alice").orElseThrow()
                + " -> the pen was silently lost");
        System.out.println("-> Fix: merge instead of overwrite (CRDTs, version vectors, app-level merge). See consistency-models.");
    }

    static void quorums() {
        header("3. Quorum settings (Dynamo / Cassandra style)");
        for (var q : List.of(new QuorumConfig(3, 1, 1), new QuorumConfig(3, 2, 2),
                new QuorumConfig(3, 3, 1), new QuorumConfig(5, 3, 3))) {
            System.out.printf("%-12s latest-read=%-5s write-tolerates=%d down, read-tolerates=%d down%n",
                    q, q.readsSeeLatestWrite(), q.writeFailuresTolerated(), q.readFailuresTolerated());
        }
    }

    static void pacelcLatency() {
        header("4. PACELC: else (no partition), latency vs consistency");
        // replicas: same AZ, another AZ, another region (Mumbai -> Frankfurt)
        List<Duration> rtts = List.of(Duration.ofMillis(1), Duration.ofMillis(3), Duration.ofMillis(120));
        for (int acks = 1; acks <= rtts.size(); acks++) {
            System.out.printf("wait for %d ack(s) -> write latency %d ms%n", acks,
                    ReplicationLatencyModel.writeLatency(rtts, acks).toMillis());
        }
        System.out.println("-> Strong consistency across regions costs a cross-region round trip on every write.");
    }

    private static void header(String title) {
        System.out.println("\n=== " + title + " ===");
    }
}
