package com.sysdesign.scalability.stateless;

import java.util.UUID;

/** One running copy of the application (one pod / one VM). */
public class AppInstance {

    private final String name;
    private final SessionStore sessions;

    public AppInstance(String name, SessionStore sessions) {
        this.name = name;
        this.sessions = sessions;
    }

    /** POST /login: creates a session and returns its id (the cookie value). */
    public String login(String user) {
        String sessionId = UUID.randomUUID().toString();
        sessions.put(sessionId, user);
        return sessionId;
    }

    /** GET /profile: needs the session created by login, possibly on another instance. */
    public String profile(String sessionId) {
        return sessions.get(sessionId)
                .map(user -> name + " served profile of " + user)
                .orElse(name + " -> 401 Unauthorized (session not found)");
    }

    public String name() { return name; }
}
