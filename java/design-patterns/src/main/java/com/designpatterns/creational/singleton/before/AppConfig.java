package com.designpatterns.creational.singleton.before;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * BEFORE: anyone can call {@code new AppConfig()}.
 * <ul>
 *   <li>Each instance repeats the expensive load.</li>
 *   <li>A change made through one instance is invisible to the others.</li>
 * </ul>
 */
public class AppConfig {

    /** Counts how often the expensive load ran. */
    static final AtomicInteger LOADS = new AtomicInteger();

    private final Map<String, String> settings = new HashMap<>();

    public AppConfig() {
        LOADS.incrementAndGet(); // imagine reading a file or calling a config server
        settings.put("env", "dev");
    }

    public String get(String key) { return settings.get(key); }

    public void set(String key, String value) { settings.put(key, value); }
}
