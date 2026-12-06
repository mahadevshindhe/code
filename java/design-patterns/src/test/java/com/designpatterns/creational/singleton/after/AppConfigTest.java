package com.designpatterns.creational.singleton.after;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class AppConfigTest {

    @Test
    void alwaysReturnsTheSameInstance() {
        assertSame(AppConfig.getInstance(), AppConfig.getInstance());
    }

    @Test
    void changesAreSeenEverywhere() {
        AppConfig.getInstance().set("feature", "on");
        assertEquals("on", AppConfig.getInstance().get("feature"));
    }

    @Test
    void isThreadSafe() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            List<Callable<AppConfig>> tasks = IntStream.range(0, 100)
                    .<Callable<AppConfig>>mapToObj(i -> AppConfig::getInstance).toList();
            AppConfig first = AppConfig.getInstance();
            for (Future<AppConfig> f : pool.invokeAll(tasks)) {
                assertSame(first, f.get());
            }
        }
    }
}
