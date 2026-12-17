package com.sysdesign.rabbit;

import com.sysdesign.rabbit.MiniRabbit.ExchangeType;
import com.sysdesign.rabbit.MiniRabbit.QueueArgs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RabbitTest {

    @Test
    void topicWildcards() {
        assertTrue(TopicMatcher.matches("order.*.created", "order.eu.created"));
        assertFalse(TopicMatcher.matches("order.*.created", "order.created"));
        assertFalse(TopicMatcher.matches("order.*.created", "order.eu.west.created"));
        assertTrue(TopicMatcher.matches("order.#", "order"));
        assertTrue(TopicMatcher.matches("order.#", "order.eu.west.created"));
        assertTrue(TopicMatcher.matches("#", "anything.at.all"));
        assertTrue(TopicMatcher.matches("#.created", "order.eu.created"));
        assertTrue(TopicMatcher.matches("a.#.z", "a.z"));
        assertFalse(TopicMatcher.matches("a.#.z", "a.b.y"));
    }

    private MiniRabbit broker(ExchangeType type, String bindingKey) {
        MiniRabbit mq = new MiniRabbit();
        mq.declareExchange("x", type);
        mq.declareQueue("q", QueueArgs.NONE);
        mq.bind("q", "x", bindingKey);
        return mq;
    }

    @Test
    void directRoutesOnExactKeyAndFanoutIgnoresIt() {
        assertEquals(1, broker(ExchangeType.DIRECT, "a").publish("x", "a", "m", 0));
        assertEquals(0, broker(ExchangeType.DIRECT, "a").publish("x", "b", "m", 0));
        assertEquals(1, broker(ExchangeType.FANOUT, "").publish("x", "whatever", "m", 0));
    }

    @Test
    void prefetchLimitsUnackedMessagesPerConsumer() {
        MiniRabbit mq = broker(ExchangeType.DIRECT, "k");
        for (int i = 0; i < 3; i++) {
            mq.publish("x", "k", "m" + i, 0);
        }
        var first = mq.next("q", "c", 1, 0).orElseThrow();
        assertTrue(mq.next("q", "c", 1, 0).isEmpty());
        assertTrue(mq.next("q", "other", 1, 0).isPresent());
        mq.ack(first.tag());
        assertTrue(mq.next("q", "c", 1, 0).isPresent());
    }

    @Test
    void requeueAndConnectionLossPutMessagesBack() {
        MiniRabbit mq = broker(ExchangeType.DIRECT, "k");
        mq.publish("x", "k", "m", 0);
        mq.nack(mq.next("q", "c", 5, 0).orElseThrow().tag(), true, 0);
        assertEquals(1, mq.depth("q"));
        mq.next("q", "c", 5, 0);
        mq.connectionLost("c");
        assertEquals(1, mq.depth("q"));
    }

    @Test
    void rejectedAndExpiredMessagesAreDeadLettered() {
        MiniRabbit mq = new MiniRabbit();
        mq.declareExchange("x", ExchangeType.DIRECT);
        mq.declareExchange("dlx", ExchangeType.FANOUT);
        mq.declareQueue("q", new QueueArgs("dlx", 1_000, 0));
        mq.declareQueue("dlq", QueueArgs.NONE);
        mq.bind("q", "x", "k");
        mq.bind("dlq", "dlx", "");

        mq.publish("x", "k", "rejected", 0);
        mq.nack(mq.next("q", "c", 5, 0).orElseThrow().tag(), false, 0);
        mq.publish("x", "k", "expired", 0);
        mq.tick(1_000);

        assertEquals(0, mq.depth("q"));
        assertEquals(2, mq.depth("dlq"));
        var d = mq.next("dlq", "ops", 5, 1_000).orElseThrow();
        assertEquals(1, d.message().deaths());
        assertEquals("k", d.message().routingKey(), "original routing key kept");
    }

    @Test
    void maxLengthDropsTheOldestIntoTheDlx() {
        MiniRabbit mq = new MiniRabbit();
        mq.declareExchange("x", ExchangeType.DIRECT);
        mq.declareExchange("dlx", ExchangeType.FANOUT);
        mq.declareQueue("q", new QueueArgs("dlx", 0, 2));
        mq.declareQueue("dlq", QueueArgs.NONE);
        mq.bind("q", "x", "k");
        mq.bind("dlq", "dlx", "");
        for (int i = 0; i < 3; i++) {
            mq.publish("x", "k", "m" + i, 0);
        }
        assertEquals(2, mq.depth("q"));
        assertEquals("m0", mq.next("dlq", "ops", 1, 0).orElseThrow().message().body());
    }
}
