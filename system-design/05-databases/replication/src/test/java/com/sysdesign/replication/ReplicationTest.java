package com.sysdesign.replication;

import com.sysdesign.replication.LeaderFollower.Mode;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ReplicationTest {

    @Test
    void asyncFollowerServesStaleDataUntilReplicated() {
        LeaderFollower db = new LeaderFollower(Mode.ASYNC, 1);
        db.write("k", "v1");
        assertNull(db.readFollower(0, "k"));
        assertEquals(1, db.lag(0));
        db.replicateAll();
        assertEquals("v1", db.readFollower(0, "k"));
        assertEquals(0, db.lag(0));
    }

    @Test
    void readYourWritesFallsBackToLeaderWhileFollowerIsBehind() {
        LeaderFollower db = new LeaderFollower(Mode.ASYNC, 1);
        long token = db.write("k", "v1");
        assertEquals("v1", db.readYourWrites(0, "k", token));
        assertEquals(1, db.leaderFallbackReads);
        db.replicateAll();
        assertEquals("v1", db.readYourWrites(0, "k", token));
        assertEquals(1, db.leaderFallbackReads, "served by the follower now");
    }

    @Test
    void asyncFailoverLosesUnreplicatedWritesAndPromotesMostCurrentFollower() {
        LeaderFollower db = new LeaderFollower(Mode.ASYNC, 2);
        for (int i = 0; i < 10; i++) {
            db.write("k" + i, "v");
        }
        db.replicate(0, 4);
        db.replicate(1, 7);
        assertEquals(3, db.failover());
        assertEquals("follower-1", db.leader().name());
        assertNull(db.readLeader("k9"));
        assertEquals(8, db.write("new", "v"), "LSNs continue from the new leader's position");
    }

    @Test
    void semiSyncLosesNothingWhenTheAckingFollowerIsPromoted() {
        LeaderFollower db = new LeaderFollower(Mode.SEMI_SYNC, 2);
        for (int i = 0; i < 10; i++) {
            db.write("k" + i, "v");
        }
        assertEquals(0, db.failover());
    }

    @Test
    void syncRefusesWritesWhenAFollowerIsDown() {
        LeaderFollower db = new LeaderFollower(Mode.SYNC, 2);
        db.write("k", "v");
        assertEquals(0, db.lag(0));
        assertEquals(0, db.lag(1));
        db.setUp(1, false);
        assertThrows(LeaderFollower.WriteUnavailableException.class, () -> db.write("k", "v2"));
    }

    @Test
    void overlappingQuorumsReadTheLatestWriteAndRepair() {
        QuorumStore q = new QuorumStore(3, 2, 2);
        assertTrue(q.overlaps());
        q.write("k", "old", Set.of(0, 1, 2));
        q.write("k", "new", Set.of(0, 1));
        assertEquals("old", q.rawValue(2, "k"));
        assertEquals("new", q.read("k", Set.of(1, 2)));
        assertEquals("new", q.rawValue(2, "k"));
        assertEquals(1, q.readRepairs);
    }

    @Test
    void nonOverlappingQuorumsCanReadStaleData() {
        QuorumStore q = new QuorumStore(3, 1, 1);
        assertFalse(q.overlaps());
        q.write("k", "old", Set.of(0, 1, 2));
        q.write("k", "new", Set.of(0));
        assertEquals("old", q.read("k", Set.of(2)));
        q.antiEntropy();
        assertEquals("new", q.read("k", Set.of(2)));
    }

    @Test
    void quorumNotMetIsAnError() {
        QuorumStore q = new QuorumStore(3, 2, 2);
        assertThrows(QuorumStore.QuorumNotMetException.class, () -> q.write("k", "v", Set.of(0)));
        assertThrows(QuorumStore.QuorumNotMetException.class, () -> q.read("k", Set.of(0)));
    }

    @Test
    void lastWriterWinsDropsAConcurrentWriteWhileUnionKeepsBoth() {
        assertEquals(Set.of("book", "mug"), ReplicationDemo.concurrentCartEdits("lww", MultiLeader.LAST_WRITER_WINS),
                "eu's pen is silently lost");
        assertEquals(Set.of("book", "pen", "mug"), ReplicationDemo.concurrentCartEdits("union", MultiLeader.UNION));
    }
}
