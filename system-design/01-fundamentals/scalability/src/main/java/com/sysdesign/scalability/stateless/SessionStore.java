package com.sysdesign.scalability.stateless;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where an app instance keeps user sessions.
 * <p>
 * {@link #local()} = state inside the JVM (stateful instance, breaks behind a load balancer).
 * {@link #shared()} = state outside the JVM; in production this is Redis via Spring Session.
 */
public interface SessionStore {

    void put(String sessionId, String user);

    Optional<String> get(String sessionId);

    static SessionStore local() {
        return new MapSessionStore(new ConcurrentHashMap<>());
    }

    /** One map shared by every instance: stands in for Redis / a database. */
    static SessionStore shared(Map<String, String> backing) {
        return new MapSessionStore(backing);
    }

    record MapSessionStore(Map<String, String> map) implements SessionStore {
        public void put(String sessionId, String user) { map.put(sessionId, user); }
        public Optional<String> get(String sessionId) { return Optional.ofNullable(map.get(sessionId)); }
    }
}
