package com.sysdesign.rabbit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * An in-memory AMQP 0-9-1 broker model: producers publish to an exchange with a routing key, bindings
 * route copies into queues, consumers take messages with a prefetch limit and ack or nack them.
 * Rejected or expired messages go to the queue's dead-letter exchange (DLX). Time is passed in.
 */
public final class MiniRabbit {

    public enum ExchangeType { DIRECT, FANOUT, TOPIC }

    /** x-dead-letter-exchange, x-message-ttl and x-max-length; null / 0 means "not set". */
    public record QueueArgs(String deadLetterExchange, long messageTtlMs, int maxLength) {
        public static final QueueArgs NONE = new QueueArgs(null, 0, 0);
    }

    /** {@code deaths} plays the role of the x-death header: how many times it was dead-lettered. */
    public record Message(String routingKey, String body, int deaths, long enqueuedAt) {
    }

    public record Delivery(long tag, String queue, Message message) {
    }

    private record Binding(String queue, String key) {
    }

    private record Queue(QueueArgs args, Deque<Message> ready) {
    }

    private final Map<String, ExchangeType> exchanges = new HashMap<>();
    private final Map<String, List<Binding>> bindings = new HashMap<>();
    private final Map<String, Queue> queues = new LinkedHashMap<>();
    private final Map<Long, Delivery> unacked = new HashMap<>();
    private final Map<Long, String> unackedBy = new HashMap<>();
    private long nextTag;

    public void declareExchange(String name, ExchangeType type) {
        exchanges.put(name, type);
        bindings.putIfAbsent(name, new ArrayList<>());
    }

    public void declareQueue(String name, QueueArgs args) {
        queues.putIfAbsent(name, new Queue(args, new ArrayDeque<>()));
    }

    public void bind(String queue, String exchange, String bindingKey) {
        bindings.get(exchange).add(new Binding(queue, bindingKey));
    }

    /** Returns how many queues got a copy. 0 = unroutable: silently dropped unless published "mandatory". */
    public int publish(String exchange, String routingKey, String body, long now) {
        return route(exchange, new Message(routingKey, body, 0, now), now);
    }

    private int route(String exchange, Message m, long now) {
        ExchangeType type = exchanges.get(exchange);
        int routed = 0;
        for (Binding b : bindings.get(exchange)) {
            boolean hit = switch (type) {
                case FANOUT -> true;
                case DIRECT -> b.key().equals(m.routingKey());
                case TOPIC -> TopicMatcher.matches(b.key(), m.routingKey());
            };
            if (hit) {
                enqueue(b.queue(), new Message(m.routingKey(), m.body(), m.deaths(), now), now);
                routed++;
            }
        }
        return routed;
    }

    private void enqueue(String queue, Message m, long now) {
        Queue q = queues.get(queue);
        q.ready().addLast(m);
        if (q.args().maxLength() > 0 && q.ready().size() > q.args().maxLength()) {
            deadLetter(q, q.ready().pollFirst(), now); // overflow=drop-head
        }
    }

    /**
     * basic.consume with basic.qos(prefetch): a consumer holds at most {@code prefetch} unacked messages.
     * Expired messages at the head are dead-lettered first.
     */
    public Optional<Delivery> next(String queue, String consumer, int prefetch, long now) {
        long held = unackedBy.values().stream().filter(consumer::equals).count();
        if (held >= prefetch) {
            return Optional.empty();
        }
        Queue q = queues.get(queue);
        expire(q, now);
        Message m = q.ready().pollFirst();
        if (m == null) {
            return Optional.empty();
        }
        Delivery d = new Delivery(++nextTag, queue, m);
        unacked.put(d.tag(), d);
        unackedBy.put(d.tag(), consumer);
        return Optional.of(d);
    }

    public void ack(long tag) {
        unacked.remove(tag);
        unackedBy.remove(tag);
    }

    /** basic.nack: requeue=true puts it back at the head (beware hot loops); false dead-letters it. */
    public void nack(long tag, boolean requeue, long now) {
        Delivery d = unacked.remove(tag);
        unackedBy.remove(tag);
        Queue q = queues.get(d.queue());
        if (requeue) {
            q.ready().addFirst(d.message());
        } else {
            deadLetter(q, d.message(), now);
        }
    }

    /** Consumer connection lost: every unacked delivery goes back to its queue. */
    public void connectionLost(String consumer) {
        unackedBy.entrySet().removeIf(e -> {
            if (!e.getValue().equals(consumer)) {
                return false;
            }
            Delivery d = unacked.remove(e.getKey());
            queues.get(d.queue()).ready().addFirst(d.message());
            return true;
        });
    }

    /** Lets time pass for TTL queues that nobody consumes from (the delayed-retry "wait" queue). */
    public void tick(long now) {
        queues.values().forEach(q -> expire(q, now));
    }

    private void expire(Queue q, long now) {
        long ttl = q.args().messageTtlMs();
        while (ttl > 0 && !q.ready().isEmpty() && q.ready().peekFirst().enqueuedAt() + ttl <= now) {
            deadLetter(q, q.ready().pollFirst(), now);
        }
    }

    private void deadLetter(Queue q, Message m, long now) {
        if (q.args().deadLetterExchange() != null) {
            route(q.args().deadLetterExchange(), new Message(m.routingKey(), m.body(), m.deaths() + 1, now), now);
        } // no DLX configured: the message is dropped
    }

    public int depth(String queue) {
        return queues.get(queue).ready().size();
    }
}
