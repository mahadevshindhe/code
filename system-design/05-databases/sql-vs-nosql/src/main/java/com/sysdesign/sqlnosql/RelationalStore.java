package com.sysdesign.sqlnosql;

import com.sysdesign.sqlnosql.Model.Customer;
import com.sysdesign.sqlnosql.Model.Order;
import com.sysdesign.sqlnosql.Model.OrderLine;
import com.sysdesign.sqlnosql.Model.PlacedOrder;
import com.sysdesign.sqlnosql.Model.Product;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Normalized tables: every fact is stored once and joined at read time. Counts rows touched so the
 * cost of each access pattern can be compared with the NoSQL models.
 */
public final class RelationalStore {

    private final Map<Long, Customer> customers = new HashMap<>();
    private final Map<Long, Product> products = new HashMap<>();
    private final Map<Long, Order> orders = new HashMap<>();
    private final Map<Long, List<OrderLine>> linesByOrder = new HashMap<>();   // index on order_line(order_id)
    private final Map<Long, List<Long>> ordersByCustomer = new HashMap<>();    // index on orders(customer_id)

    public long rowsRead;
    public long rowsWritten;

    public void insert(Customer c) {
        customers.put(c.id(), c);
        rowsWritten++;
    }

    public void insert(Product p) {
        products.put(p.id(), p);
        rowsWritten++;
    }

    /** One transaction: the order row plus its line rows. */
    public void insert(PlacedOrder po) {
        orders.put(po.order().id(), po.order());
        ordersByCustomer.computeIfAbsent(po.order().customerId(), k -> new ArrayList<>()).add(po.order().id());
        linesByOrder.put(po.order().id(), List.copyOf(po.lines()));
        rowsWritten += 1 + po.lines().size();
    }

    /** SELECT ... FROM orders o JOIN order_line l ON ... JOIN product p ON ... WHERE o.customer_id = ? */
    public List<String> orderSummaries(long customerId) {
        List<String> out = new ArrayList<>();
        for (long orderId : ordersByCustomer.getOrDefault(customerId, List.of())) {
            rowsRead++; // order row
            for (OrderLine l : linesByOrder.get(orderId)) {
                rowsRead += 2; // line row + joined product row
                out.add("order " + orderId + ": " + l.qty() + " x " + products.get(l.productId()).name());
            }
        }
        return out;
    }

    /** UPDATE product SET name = ? WHERE id = ?: the name lives in exactly one row. */
    public void renameProduct(long productId, String name) {
        Product p = products.get(productId);
        products.put(productId, new Product(productId, name, p.priceCents()));
        rowsWritten++;
    }

    /** An ad-hoc query nobody planned for: SQL answers it with a scan and a join, no schema change. */
    public Map<String, Long> revenueByProduct() {
        Map<String, Long> revenue = new TreeMap<>();
        for (List<OrderLine> lines : linesByOrder.values()) {
            for (OrderLine l : lines) {
                rowsRead += 2;
                Product p = products.get(l.productId());
                revenue.merge(p.name(), p.priceCents() * l.qty(), Long::sum);
            }
        }
        return revenue;
    }

    public String customerName(long id) {
        return customers.get(id).name();
    }
}
