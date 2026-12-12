package com.example.micrometer.inventory;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/**
 * MeterBinder: the pattern Micrometer itself uses for JVM, Tomcat, HikariCP metrics.
 * Spring Boot calls bindTo() for every MeterBinder bean once the registry is ready.
 * The meters sample state owned elsewhere instead of being updated on every write.
 */
@Component
public class InventoryMetrics implements MeterBinder {

    // shortcut: fixed in-memory catalogue, a real service would read stock from its database
    private final Map<String, AtomicInteger> stockBySku = new ConcurrentHashMap<>(Map.of(
            "SKU-BOOK", new AtomicInteger(40),
            "SKU-PEN", new AtomicInteger(200),
            "SKU-LAPTOP", new AtomicInteger(5)));
    private final LongAdder restocks = new LongAdder();

    @Override
    public void bindTo(MeterRegistry registry) {
        // Gauge per SKU: bounded tag set (catalogue size), value read at scrape time
        stockBySku.forEach((sku, level) -> Gauge.builder("inventory.stock.level", level, AtomicInteger::get)
                .description("Units on hand")
                .baseUnit("units")
                .tag("sku", sku)
                .register(registry));

        // FunctionCounter: a monotonic count kept by someone else, Micrometer only reads it
        FunctionCounter.builder("inventory.restocks", restocks, LongAdder::sum)
                .description("Restock operations")
                .register(registry);
    }

    public void restock(String sku, int units) {
        AtomicInteger level = stockBySku.get(sku);
        if (level == null) {
            throw new IllegalArgumentException("Unknown SKU " + sku);
        }
        level.addAndGet(units);
        restocks.increment();
    }

    public Map<String, Integer> levels() {
        Map<String, Integer> view = new ConcurrentHashMap<>();
        stockBySku.forEach((sku, level) -> view.put(sku, level.get()));
        return view;
    }
}
