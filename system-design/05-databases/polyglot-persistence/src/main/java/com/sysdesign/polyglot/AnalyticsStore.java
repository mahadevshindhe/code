package com.sysdesign.polyglot;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * A pre-aggregated analytics table (revenue per day), standing in for a warehouse or ClickHouse.
 * Aggregates are where duplicates hurt most: a redelivered event must not be counted twice, so the
 * consumer keeps the last applied version and amount per order and applies only the difference.
 */
public final class AnalyticsStore implements Consumer<OrderEvent> {

    private record Applied(long version, long amountCents, String day) {
    }

    private final Map<Long, Applied> perOrder = new HashMap<>();
    private final Map<String, Long> revenueByDay = new TreeMap<>();

    @Override
    public void accept(OrderEvent e) {
        Applied prev = perOrder.get(e.orderId());
        if (prev != null && prev.version() >= e.version()) {
            return;
        }
        if (prev != null) {
            revenueByDay.merge(prev.day(), -prev.amountCents(), Long::sum);
        }
        revenueByDay.merge(e.day(), e.amountCents(), Long::sum);
        perOrder.put(e.orderId(), new Applied(e.version(), e.amountCents(), e.day()));
    }

    public Map<String, Long> revenueByDay() {
        return Map.copyOf(revenueByDay);
    }

    public long revenue(String day) {
        return revenueByDay.getOrDefault(day, 0L);
    }
}
