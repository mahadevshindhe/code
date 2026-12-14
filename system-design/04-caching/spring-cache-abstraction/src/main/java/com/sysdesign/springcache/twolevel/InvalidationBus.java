package com.sysdesign.springcache.twolevel;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stand-in for Redis pub/sub (or Kafka): when one instance changes an entry, the others drop their
 * local copy. Like Redis pub/sub it is fire-and-forget: a subscriber that is offline misses messages,
 * which is why the local TTL must stay short.
 */
public final class InvalidationBus {

    public record Message(String origin, String cache, Object key) {
    }

    public interface Listener {
        void onInvalidate(Message message);
    }

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean enabled = true;

    public void subscribe(Listener l) {
        listeners.add(l);
    }

    public void publish(Message m) {
        if (enabled) {
            listeners.forEach(l -> l.onInvalidate(m));
        }
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
