package com.sysdesign.queues;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Publish/subscribe with durable subscriptions (SNS -> SQS, JMS topics with durable subscribers,
 * Google Pub/Sub). Every subscription gets its own copy of each message, and inside a subscription
 * the copies are shared by competing consumers: pub/sub between services, point-to-point within one.
 */
public final class PubSubTopic {

    private final Map<String, WorkQueue> subscriptions = new LinkedHashMap<>();
    private int published;

    public WorkQueue subscribe(String subscription) {
        return subscriptions.computeIfAbsent(subscription, WorkQueue::new);
    }

    /** Fan-out: one copy per subscription that exists now. A subscription created later sees nothing old. */
    public void publish(String id, String body) {
        published++;
        subscriptions.values().forEach(q -> q.send(id, body));
    }

    public int published() {
        return published;
    }
}
