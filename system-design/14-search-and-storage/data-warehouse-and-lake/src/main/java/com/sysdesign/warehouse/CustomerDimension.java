package com.sysdesign.warehouse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A slowly changing dimension, type 2: a change closes the current row and adds a new one with its own
 * surrogate key, so old facts keep pointing at what was true when they happened.
 */
public final class CustomerDimension {

    /** Valid from {@code validFrom} (inclusive) to {@code validTo} (exclusive; null = current row). */
    public record Row(int surrogateKey, String customer, String region, LocalDate validFrom, LocalDate validTo) {
    }

    private final Map<String, List<Row>> history = new HashMap<>();
    private int nextKey = 1;

    public void upsert(String customer, String region, LocalDate from) {
        List<Row> rows = history.computeIfAbsent(customer, c -> new ArrayList<>());
        if (!rows.isEmpty()) {
            Row current = rows.getLast();
            if (current.region().equals(region)) {
                return;
            }
            if (!from.isAfter(current.validFrom())) {
                throw new IllegalArgumentException("late change for " + customer + ": " + from + " is not after " + current.validFrom());
            }
            rows.set(rows.size() - 1,
                    new Row(current.surrogateKey(), customer, current.region(), current.validFrom(), from));
        }
        rows.add(new Row(nextKey++, customer, region, from, null));
    }

    public Optional<Row> asOf(String customer, LocalDate day) {
        return history(customer).stream()
                .filter(r -> !day.isBefore(r.validFrom()) && (r.validTo() == null || day.isBefore(r.validTo())))
                .findFirst();
    }

    public List<Row> history(String customer) {
        return List.copyOf(history.getOrDefault(customer, List.of()));
    }
}
