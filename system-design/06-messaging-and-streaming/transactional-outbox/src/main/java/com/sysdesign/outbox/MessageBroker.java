package com.sysdesign.outbox;

import java.util.ArrayList;
import java.util.List;

/** Stands in for Kafka / RabbitMQ. It can be switched off to simulate an outage. */
public final class MessageBroker {

    public record Event(String eventId, String key, String type, String payload) {
    }

    private final List<Event> published = new ArrayList<>();
    private boolean available = true;

    public void publish(Event e) {
        if (!available) {
            throw new IllegalStateException("broker unavailable");
        }
        published.add(e);
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public List<Event> published() {
        return published;
    }
}
