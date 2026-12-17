package com.sysdesign.kafka;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KafkaTest {

    @Test
    void sameKeyAlwaysGoesToTheSamePartitionWithIncreasingOffsets() {
        Topic t = new Topic("t", 4);
        var a = t.send("order-1", "created", 0);
        var b = t.send("order-1", "paid", 0);
        assertEquals(a.partition(), b.partition());
        assertEquals(a.offset() + 1, b.offset());
    }

    @Test
    void nullKeysAreSpreadAcrossPartitions() {
        Topic t = new Topic("t", 3);
        for (int i = 0; i < 3; i++) {
            t.send(null, "v", 0);
        }
        for (int p = 0; p < 3; p++) {
            assertEquals(1, t.partition(p).size());
        }
    }

    @Test
    void eachPartitionHasOneOwnerAndExtraConsumersIdle() {
        Topic t = new Topic("t", 2);
        ConsumerGroup g = new ConsumerGroup(t);
        g.join("a");
        g.join("b");
        g.join("c");
        var assignment = g.assignment();
        assertEquals(2, assignment.values().stream().mapToInt(List::size).sum());
        assertEquals(1, assignment.values().stream().filter(List::isEmpty).count());
    }

    @Test
    void uncommittedRecordsAreRedeliveredAfterRebalance() {
        Topic t = new Topic("t", 1);
        t.send("k", "v0", 0);
        t.send("k", "v1", 0);
        ConsumerGroup g = new ConsumerGroup(t);
        g.join("a");
        assertEquals(2, g.poll("a", 10).size());
        assertTrue(g.poll("a", 10).isEmpty(), "position advanced without commit");
        g.join("b"); // rebalance drops uncommitted positions
        String owner = g.assignment().get("a").isEmpty() ? "b" : "a";
        assertEquals(2, g.poll(owner, 10).size());
        g.commit(owner);
        assertEquals(0, g.lag());
    }

    @Test
    void lagAndReplay() {
        Topic t = new Topic("t", 2);
        for (int i = 0; i < 5; i++) {
            t.send("k" + i, "v", 0);
        }
        ConsumerGroup g = new ConsumerGroup(t);
        g.join("a");
        assertEquals(5, g.lag());
        g.poll("a", 100);
        g.commit("a");
        assertEquals(0, g.lag());
        g.resetToEarliest();
        assertEquals(5, g.lag());
        assertEquals(5, g.poll("a", 100).size());
    }

    @Test
    void retentionDeletesOldRecordsButKeepsOffsets() {
        PartitionLog log = new PartitionLog();
        for (int i = 0; i < 5; i++) {
            log.append("k", "v" + i, i * 100L);
        }
        assertEquals(2, log.enforceRetention(500, 300));
        assertEquals(2, log.startOffset());
        assertEquals(5, log.endOffset());
        assertEquals(2, log.read(0, 10).get(0).offset());
    }

    @Test
    void consumerBehindLogStartSkipsDeletedRecords() {
        Topic t = new Topic("t", 1);
        for (int i = 0; i < 4; i++) {
            t.send("k", "v" + i, i);
        }
        t.partition(0).enforceRetention(4, 2);
        ConsumerGroup g = new ConsumerGroup(t);
        g.join("a");
        assertEquals(2, g.poll("a", 10).get(0).offset());
    }

    @Test
    void compactionKeepsLatestPerKeyAndRemovesTombstones() {
        PartitionLog log = new PartitionLog();
        log.append("a", "1", 0);
        log.append("b", "1", 0);
        log.append("a", "2", 0);
        log.append("b", null, 0);
        assertEquals(3, log.compact());
        var left = log.read(0, 10);
        assertEquals(1, left.size());
        assertEquals("2", left.get(0).value());
        assertEquals(2, left.get(0).offset());
    }
}
