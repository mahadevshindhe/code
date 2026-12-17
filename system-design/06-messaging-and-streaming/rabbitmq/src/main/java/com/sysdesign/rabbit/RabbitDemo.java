package com.sysdesign.rabbit;

import com.sysdesign.rabbit.MiniRabbit.ExchangeType;
import com.sysdesign.rabbit.MiniRabbit.QueueArgs;

import java.util.List;

/** Runs every RabbitMQ scenario in order. */
public class RabbitDemo {

    public static void main(String[] args) {
        exchangeTypes();
        topicPatterns();
        prefetch();
        delayedRetryWithDlx();
    }

    static void exchangeTypes() {
        header("1. Direct vs fanout: routing by exact key vs copy to every bound queue");
        MiniRabbit mq = new MiniRabbit();
        mq.declareExchange("logs.direct", ExchangeType.DIRECT);
        mq.declareExchange("logs.fanout", ExchangeType.FANOUT);
        for (String q : List.of("errors", "all", "archive")) {
            mq.declareQueue(q, QueueArgs.NONE);
        }
        mq.bind("errors", "logs.direct", "error");
        mq.bind("all", "logs.direct", "error");
        mq.bind("all", "logs.direct", "info");
        mq.bind("archive", "logs.fanout", "");
        System.out.println("direct 'error' -> " + mq.publish("logs.direct", "error", "disk full", 0) + " queues");
        System.out.println("direct 'info'  -> " + mq.publish("logs.direct", "info", "started", 0) + " queue");
        System.out.println("direct 'debug' -> " + mq.publish("logs.direct", "debug", "x=1", 0) + " queues (unroutable, dropped: use mandatory + return listener or an alternate exchange)");
        System.out.println("fanout         -> " + mq.publish("logs.fanout", "ignored", "audit", 0) + " queue");
    }

    static void topicPatterns() {
        header("2. Topic exchange: '*' = one word, '#' = zero or more");
        for (String key : List.of("order.eu.created", "order.us.created", "order.eu.paid", "order.eu.refund.partial")) {
            System.out.printf("%-24s order.*.created=%-5s order.eu.#=%-5s #.partial=%s%n", key,
                    TopicMatcher.matches("order.*.created", key),
                    TopicMatcher.matches("order.eu.#", key),
                    TopicMatcher.matches("#.partial", key));
        }
    }

    static void prefetch() {
        header("3. Prefetch (basic.qos): a consumer holds at most N unacked messages");
        MiniRabbit mq = new MiniRabbit();
        mq.declareExchange("jobs", ExchangeType.DIRECT);
        mq.declareQueue("work", QueueArgs.NONE);
        mq.bind("work", "jobs", "job");
        for (int i = 0; i < 5; i++) {
            mq.publish("jobs", "job", "job-" + i, 0);
        }
        int taken = 0;
        while (mq.next("work", "slow-consumer", 2, 0).isPresent()) {
            taken++;
        }
        System.out.println("slow-consumer (prefetch=2) holds " + taken + ", left in queue for others: " + mq.depth("work"));
        mq.connectionLost("slow-consumer");
        System.out.println("slow-consumer's connection dropped -> unacked requeued, queue depth " + mq.depth("work"));
    }

    static void delayedRetryWithDlx() {
        header("4. Retry with back-off: nack -> DLX -> wait queue (TTL 5s) -> DLX -> back to work queue");
        MiniRabbit mq = new MiniRabbit();
        mq.declareExchange("orders", ExchangeType.DIRECT);
        mq.declareExchange("orders.retry", ExchangeType.DIRECT);
        mq.declareExchange("orders.parking", ExchangeType.FANOUT);
        mq.declareQueue("orders.work", new QueueArgs("orders.retry", 0, 0));
        mq.declareQueue("orders.wait", new QueueArgs("orders", 5_000, 0));
        mq.declareQueue("orders.parking-lot", QueueArgs.NONE);
        mq.bind("orders.work", "orders", "order.created");
        mq.bind("orders.wait", "orders.retry", "order.created");
        mq.bind("orders.parking-lot", "orders.parking", "");

        mq.publish("orders", "order.created", "order-7", 0);
        long now = 0;
        while (true) {
            var d = mq.next("orders.work", "worker", 10, now);
            if (d.isEmpty()) {
                break;
            }
            // each pass through work -> wait -> work adds two deaths (rejected + expired)
            int failures = d.get().message().deaths() / 2 + 1;
            if (failures >= 3) {
                mq.publish("orders.parking", "order.created", d.get().message().body(), now);
                mq.ack(d.get().tag());
                System.out.println("t=" + now / 1000 + "s attempt " + failures + " failed -> parked for a human");
                break;
            }
            System.out.println("t=" + now / 1000 + "s attempt " + failures + " failed (payment API down) -> nack, retry in 5s");
            mq.nack(d.get().tag(), false, now);
            now += 5_000;
            mq.tick(now);
        }
        System.out.println("parking-lot depth: " + mq.depth("orders.parking-lot"));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
