package com.sysdesign.replication;

import com.sysdesign.replication.LeaderFollower.Mode;

import java.util.Set;
import java.util.function.BinaryOperator;

/** Runs every replication scenario in order. */
public class ReplicationDemo {

    public static void main(String[] args) {
        replicationLag();
        readYourWrites();
        failoverLoss();
        quorums();
        multiLeaderConflicts();
    }

    static void replicationLag() {
        header("1. Async replication lag: a follower read right after a write");
        LeaderFollower db = new LeaderFollower(Mode.ASYNC, 2);
        db.write("profile:42", "name=Ann");
        db.replicateAll();
        db.write("profile:42", "name=Anna");
        db.replicate(1, 1); // follower-1 is fast, follower-0 is behind
        System.out.println("leader     : " + db.readLeader("profile:42"));
        System.out.println("follower-0 : " + db.readFollower(0, "profile:42") + "   (lag " + db.lag(0) + " entry)");
        System.out.println("follower-1 : " + db.readFollower(1, "profile:42") + "  (lag " + db.lag(1) + ")");
    }

    static void readYourWrites() {
        header("2. Read-your-writes with an LSN token");
        LeaderFollower db = new LeaderFollower(Mode.ASYNC, 1);
        long token = db.write("cart:7", "3 items");
        System.out.println("plain follower read       : " + db.readFollower(0, "cart:7"));
        System.out.println("read with token (LSN " + token + ")  : " + db.readYourWrites(0, "cart:7", token)
                + "   (follower behind -> leader)");
        db.replicateAll();
        System.out.println("after catch-up, with token: " + db.readYourWrites(0, "cart:7", token)
                + "   (served by the follower; leader fallbacks so far: " + db.leaderFallbackReads + ")");
    }

    static void failoverLoss() {
        header("3. Leader crash after 100 acknowledged writes (async followers had received 90 and 60)");
        for (Mode mode : Mode.values()) {
            LeaderFollower db = new LeaderFollower(mode, 2);
            for (int i = 0; i < 100; i++) {
                db.write("k" + i, "v" + i);
                if (mode == Mode.ASYNC && i < 90) {
                    db.replicate(0, 1);
                }
                if (mode != Mode.SYNC && i < 60) {
                    db.replicate(1, 1);
                }
            }
            long lost = db.failover();
            System.out.printf("%-9s -> promoted %s, %d acknowledged writes lost%n", mode, db.leader().name(), lost);
        }
        LeaderFollower sync = new LeaderFollower(Mode.SYNC, 2);
        sync.setUp(1, false);
        try {
            sync.write("k", "v");
        } catch (LeaderFollower.WriteUnavailableException e) {
            System.out.println("SYNC with one follower down -> " + e.getMessage());
        }
    }

    static void quorums() {
        header("4. Leaderless quorums, N=3: a write reaches replicas {0,1}, a read asks {1,2} or {2}");
        QuorumStore strict = new QuorumStore(3, 2, 2);
        strict.write("stock:9", "old", Set.of(0, 1, 2));
        strict.write("stock:9", "new", Set.of(0, 1));
        System.out.println("W=2 R=2 (W+R>N): read {1,2} -> " + strict.read("stock:9", Set.of(1, 2))
                + ", replica 2 repaired to " + strict.rawValue(2, "stock:9"));

        QuorumStore loose = new QuorumStore(3, 1, 1);
        loose.write("stock:9", "old", Set.of(0, 1, 2));
        loose.write("stock:9", "new", Set.of(0, 1));
        System.out.println("W=1 R=1 (W+R<=N): read {2}   -> " + loose.read("stock:9", Set.of(2)) + "   (stale)");
        loose.antiEntropy();
        System.out.println("after anti-entropy repair  -> " + loose.read("stock:9", Set.of(2)));
    }

    static void multiLeaderConflicts() {
        header("5. Multi-leader: both regions edit cart:5 while disconnected");
        concurrentCartEdits("last writer wins", MultiLeader.LAST_WRITER_WINS);
        concurrentCartEdits("union merge", MultiLeader.UNION);
    }

    /** eu adds a pen, us adds a mug, then the regions sync. Returns what both regions hold afterwards. */
    public static Set<String> concurrentCartEdits(String label, BinaryOperator<MultiLeader.Stamped> resolver) {
        MultiLeader db = new MultiLeader("eu", "us");
        db.write("eu", "cart:5", Set.of("book"), 1_000);
        db.sync(MultiLeader.LAST_WRITER_WINS);
        db.write("eu", "cart:5", Set.of("book", "pen"), 2_000);
        db.write("us", "cart:5", Set.of("book", "mug"), 2_001); // us clock is 1 ms ahead
        int conflicts = db.sync(resolver);
        System.out.printf("%-17s -> %d conflict, both regions now hold %s%n", label, conflicts, db.read("eu", "cart:5"));
        return db.read("us", "cart:5");
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
