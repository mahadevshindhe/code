package com.sysdesign.eda;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * An append-only event store (EventStoreDB, Axon Server, or a Postgres table with a unique
 * (stream_id, version) constraint). Each aggregate is a stream; appends carry the version the writer
 * read, and a mismatch means someone else wrote first (optimistic concurrency). All events also get a
 * global position, which projections use to catch up and to resume after a restart.
 */
public final class EventStore {

    public record StoredEvent(long position, String streamId, int version, Object event) {
    }

    public static final class ConcurrencyException extends RuntimeException {
        ConcurrencyException(String msg) {
            super(msg);
        }
    }

    private final List<StoredEvent> all = new ArrayList<>();
    private final Map<String, List<StoredEvent>> streams = new HashMap<>();
    private final List<Consumer<StoredEvent>> subscribers = new ArrayList<>();

    /** Appends events if the stream is still at {@code expectedVersion} (0 = new stream). */
    public void append(String streamId, int expectedVersion, List<?> events) {
        List<StoredEvent> stream = streams.computeIfAbsent(streamId, k -> new ArrayList<>());
        if (stream.size() != expectedVersion) {
            throw new ConcurrencyException(streamId + " is at version " + stream.size() + ", expected " + expectedVersion);
        }
        for (Object e : events) {
            StoredEvent se = new StoredEvent(all.size() + 1, streamId, stream.size() + 1, e);
            stream.add(se);
            all.add(se);
            subscribers.forEach(s -> s.accept(se));
        }
    }

    public List<Object> load(String streamId) {
        return streams.getOrDefault(streamId, List.of()).stream().map(StoredEvent::event).toList();
    }

    /** Events after {@code position}, in global order: how a new or rebuilt projection catches up. */
    public List<StoredEvent> readAll(long afterPosition) {
        return all.stream().filter(e -> e.position() > afterPosition).toList();
    }

    public void subscribe(Consumer<StoredEvent> subscriber) {
        subscribers.add(subscriber);
    }
}
