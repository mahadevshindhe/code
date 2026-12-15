package com.sysdesign.sqlnosql;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Document model (MongoDB style): an order is one document that embeds what is read with it, the
 * customer name and a snapshot of each product. One read returns the whole aggregate; the price is
 * duplication.
 */
public final class DocumentStore {

    public record LineDoc(long productId, String productName, long priceCents, int qty) {
    }

    public record OrderDoc(long id, long customerId, String customerName, LocalDate date, List<LineDoc> lines) {
    }

    private final Map<Long, OrderDoc> orders = new HashMap<>();
    private final Map<Long, List<Long>> byCustomer = new HashMap<>(); // secondary index on customerId

    public long docsRead;
    public long docsWritten;

    /** A single-document write is atomic in every document database: no multi-row transaction needed. */
    public void insert(OrderDoc doc) {
        orders.put(doc.id(), doc);
        byCustomer.computeIfAbsent(doc.customerId(), k -> new ArrayList<>()).add(doc.id());
        docsWritten++;
    }

    public List<String> orderSummaries(long customerId) {
        List<String> out = new ArrayList<>();
        for (long id : byCustomer.getOrDefault(customerId, List.of())) {
            OrderDoc d = orders.get(id);
            docsRead++; // one document holds the order, its lines and product names
            d.lines().forEach(l -> out.add("order " + id + ": " + l.qty() + " x " + l.productName()));
        }
        return out;
    }

    /**
     * Renaming a product means rewriting every document that copied its name. Whether to do that is a
     * domain question: an order should usually keep the name it was bought under.
     */
    public int renameProductEverywhere(long productId, String name) {
        int rewritten = 0;
        for (OrderDoc d : List.copyOf(orders.values())) {
            docsRead++;
            if (d.lines().stream().anyMatch(l -> l.productId() == productId)) {
                List<LineDoc> lines = d.lines().stream()
                        .map(l -> l.productId() == productId ? new LineDoc(productId, name, l.priceCents(), l.qty()) : l)
                        .toList();
                orders.put(d.id(), new OrderDoc(d.id(), d.customerId(), d.customerName(), d.date(), lines));
                docsWritten++;
                rewritten++;
            }
        }
        return rewritten;
    }

    public OrderDoc get(long orderId) {
        docsRead++;
        return orders.get(orderId);
    }
}
