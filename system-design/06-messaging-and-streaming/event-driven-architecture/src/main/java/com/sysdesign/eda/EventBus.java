package com.sysdesign.eda;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A synchronous in-process event bus, like Spring's ApplicationEventPublisher. Publishers don't know
 * the subscribers. A failing subscriber is recorded and skipped so it can't break the others; across
 * services the same role is played by a broker (Kafka, RabbitMQ) with retries and a DLQ.
 */
public final class EventBus {

    private record Subscription(String name, Class<?> type, Consumer<Object> handler) {
    }

    private final List<Subscription> subscriptions = new ArrayList<>();
    private final List<Object> published = new ArrayList<>();
    private final Map<String, String> failures = new LinkedHashMap<>();

    public <T> void subscribe(String name, Class<T> type, Consumer<T> handler) {
        subscriptions.add(new Subscription(name, type, e -> handler.accept(type.cast(e))));
    }

    public void publish(Object event) {
        published.add(event);
        for (Subscription s : List.copyOf(subscriptions)) {
            if (s.type().isInstance(event)) {
                try {
                    s.handler().accept(event);
                } catch (RuntimeException ex) {
                    failures.put(s.name() + " <- " + event.getClass().getSimpleName(), ex.getMessage());
                }
            }
        }
    }

    public List<Object> published() {
        return published;
    }

    public Map<String, String> failures() {
        return failures;
    }
}
