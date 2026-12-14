package com.examples.concurrency.lab02;

import java.util.Map;

/**
 * Lab 02: an immutable object. Final fields plus no escaping {@code this} give it the JMM
 * initialization-safety guarantee: any thread that sees the reference sees the fields.
 */
public final class Config {

    private final String endpoint;
    private final int timeoutMillis;
    private final Map<String, String> headers;

    public Config(String endpoint, int timeoutMillis, Map<String, String> headers) {
        this.endpoint = endpoint;
        this.timeoutMillis = timeoutMillis;
        this.headers = Map.copyOf(headers);   // defensive, unmodifiable copy
    }

    public String endpoint() {
        return endpoint;
    }

    public int timeoutMillis() {
        return timeoutMillis;
    }

    public Map<String, String> headers() {
        return headers;
    }

    /** "Wither": change = new object. Readers swap the reference, never mutate. */
    public Config withTimeout(int newTimeout) {
        return new Config(endpoint, newTimeout, headers);
    }
}
