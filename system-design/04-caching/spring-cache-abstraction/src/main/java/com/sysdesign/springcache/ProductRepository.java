package com.sysdesign.springcache;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** The slow source of truth. Every call is counted: that is what the cache should save. */
public class ProductRepository {

    private final Map<Long, Product> rows = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile long latencyMillis;

    public ProductRepository() {
        for (long id = 1; id <= 100; id++) {
            rows.put(id, new Product(id, "product-" + id, BigDecimal.valueOf(10 + id)));
        }
    }

    public Product findById(long id) {
        hit();
        return rows.get(id);
    }

    public List<Product> search(String query, int page) {
        hit();
        return rows.values().stream().filter(p -> p.name().contains(query)).sorted(java.util.Comparator.comparing(Product::id))
                .skip(page * 10L).limit(10).toList();
    }

    public Product save(Product p) {
        hit();
        rows.put(p.id(), p);
        return p;
    }

    public void delete(long id) {
        hit();
        rows.remove(id);
    }

    private void hit() {
        calls.incrementAndGet();
        if (latencyMillis > 0) {
            try {
                Thread.sleep(latencyMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public void setLatencyMillis(long latencyMillis) {
        this.latencyMillis = latencyMillis;
    }

    public int calls() {
        return calls.get();
    }

    public void resetCalls() {
        calls.set(0);
    }
}
