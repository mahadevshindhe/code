package com.sysdesign.consistency.optimistic;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prevents lost updates with optimistic locking: every row has a version, and an update succeeds
 * only if the version is still the one the caller read.
 * <pre>UPDATE account SET balance = ?, version = version + 1 WHERE id = ? AND version = ?</pre>
 * JPA does this automatically for entities with a {@code @Version} field and throws
 * {@code OptimisticLockException} when 0 rows are updated. The caller reloads and retries.
 */
public class VersionedRepository<V> {

    public record Row<V>(V value, long version) {}

    public static class StaleVersionException extends RuntimeException {
        public StaleVersionException(String id, long expected, long actual) {
            super("row %s changed: expected version %d, found %d".formatted(id, expected, actual));
        }
    }

    private final Map<String, Row<V>> rows = new ConcurrentHashMap<>();

    public void insert(String id, V value) {
        if (rows.putIfAbsent(id, new Row<>(value, 0)) != null) throw new IllegalStateException(id + " exists");
    }

    public Optional<Row<V>> find(String id) {
        return Optional.ofNullable(rows.get(id));
    }

    /** Compare-and-set on the version, atomic like the UPDATE ... WHERE version = ? statement. */
    public Row<V> update(String id, V newValue, long expectedVersion) {
        return rows.compute(id, (k, current) -> {
            if (current == null) throw new IllegalArgumentException("no row " + id);
            if (current.version() != expectedVersion) throw new StaleVersionException(id, expectedVersion, current.version());
            return new Row<>(newValue, current.version() + 1);
        });
    }

    /** No version check: the second writer silently overwrites the first (the lost-update bug). */
    public void blindUpdate(String id, V newValue) {
        rows.computeIfPresent(id, (k, current) -> new Row<>(newValue, current.version() + 1));
    }
}
