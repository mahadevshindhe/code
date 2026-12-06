package com.designpatterns.creational.singleton.after;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AFTER: exactly one instance, created lazily and thread-safely.
 * The private constructor blocks {@code new}; the holder class is loaded only
 * on the first {@link #getInstance()} call, and the JVM guarantees class
 * initialisation happens once, so no locking is needed.
 */
public final class AppConfig {

    private final Map<String, String> settings = new ConcurrentHashMap<>();

    private AppConfig() {
        settings.put("env", "dev");
    }

    private static final class Holder {
        private static final AppConfig INSTANCE = new AppConfig();
    }

    public static AppConfig getInstance() {
        return Holder.INSTANCE;
    }

    public String get(String key) { return settings.get(key); }

    public void set(String key, String value) { settings.put(key, value); }
}
