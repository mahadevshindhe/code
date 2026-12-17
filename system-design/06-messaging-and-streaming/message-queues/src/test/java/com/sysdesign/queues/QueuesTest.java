package com.sysdesign.queues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QueuesTest {

    @Test
    void eachMessageGoesToExactlyOneConsumer() {
        WorkQueue q = new WorkQueue("q", 1_000, 5, null);
        q.send("1", "a");
        q.send("2", "b");
        var a = q.receive("A", 0).orElseThrow();
        var b = q.receive("B", 0).orElseThrow();
        assertNotEquals(a.message().id(), b.message().id());
        assertTrue(q.receive("C", 0).isEmpty());
        assertTrue(q.ack(a.receipt()));
        assertTrue(q.ack(b.receipt()));
        assertEquals(0, q.depth() + q.inFlightCount());
    }

    @Test
    void unackedMessageIsRedeliveredAfterVisibilityTimeout() {
        WorkQueue q = new WorkQueue("q", 1_000, 5, null);
        q.send("1", "a");
        var first = q.receive("A", 0).orElseThrow();
        assertTrue(q.receive("B", 999).isEmpty(), "still hidden");
        var again = q.receive("B", 1_000).orElseThrow();
        assertEquals("1", again.message().id());
        assertEquals(2, again.message().receiveCount());
        assertFalse(q.ack(first.receipt()), "stale receipt");
        assertTrue(q.ack(again.receipt()));
    }

    @Test
    void poisonMessageMovesToDeadLetterQueueAfterMaxReceives() {
        WorkQueue dlq = new WorkQueue("dlq");
        WorkQueue q = new WorkQueue("q", 1_000, 3, dlq);
        q.send("bad", "x");
        for (int i = 0; i < 3; i++) {
            q.nack(q.receive("A", 0).orElseThrow().receipt());
        }
        assertEquals(0, q.depth());
        assertEquals(1, dlq.depth());
        assertEquals("bad", dlq.receive("ops", 0).orElseThrow().message().id());
    }

    @Test
    void timedOutMessagesAlsoCountTowardsDeadLettering() {
        WorkQueue dlq = new WorkQueue("dlq");
        WorkQueue q = new WorkQueue("q", 10, 2, dlq);
        q.send("slow", "x");
        q.receive("A", 0);
        q.receive("A", 10);
        assertTrue(q.receive("A", 20).isEmpty());
        assertEquals(1, dlq.depth());
    }

    @Test
    void pubSubDeliversACopyToEverySubscriptionThatExistsAtPublishTime() {
        PubSubTopic topic = new PubSubTopic();
        WorkQueue s1 = topic.subscribe("s1");
        WorkQueue s2 = topic.subscribe("s2");
        topic.publish("e1", "x");
        WorkQueue late = topic.subscribe("late");
        topic.publish("e2", "y");
        assertEquals(2, s1.depth());
        assertEquals(2, s2.depth());
        assertEquals(1, late.depth());
        assertSame(s1, topic.subscribe("s1"));
    }
}
