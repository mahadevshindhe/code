package com.sysdesign.sqlnosql;

import com.sysdesign.sqlnosql.DocumentStore.LineDoc;
import com.sysdesign.sqlnosql.DocumentStore.OrderDoc;
import com.sysdesign.sqlnosql.Model.Customer;
import com.sysdesign.sqlnosql.Model.Order;
import com.sysdesign.sqlnosql.Model.OrderLine;
import com.sysdesign.sqlnosql.Model.PlacedOrder;
import com.sysdesign.sqlnosql.Model.Product;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/** Loads the same orders into a relational, a document and a wide-column model and compares access patterns. */
public class SqlVsNoSqlDemo {

    public static final int CUSTOMERS = 1_000;
    public static final int PRODUCTS = 50;
    public static final int ORDERS = 20_000;

    public record Stores(RelationalStore sql, DocumentStore doc, WideColumnStore wide) {
    }

    public static void main(String[] args) {
        Stores s = load(42);
        readTheAggregate(s);
        renameAProduct(s);
        adHocQuery(s);
    }

    public static Stores load(long seed) {
        Random rnd = new Random(seed);
        RelationalStore sql = new RelationalStore();
        DocumentStore doc = new DocumentStore();
        WideColumnStore wide = new WideColumnStore();
        List<Product> products = new ArrayList<>();
        for (int p = 1; p <= PRODUCTS; p++) {
            Product product = new Product(p, "product-" + p, 500L + rnd.nextInt(10_000));
            products.add(product);
            sql.insert(product);
        }
        for (int c = 1; c <= CUSTOMERS; c++) {
            sql.insert(new Customer(c, "customer-" + c));
        }
        LocalDate start = LocalDate.of(2026, 1, 1);
        for (long o = 1; o <= ORDERS; o++) {
            long customerId = 1 + rnd.nextInt(CUSTOMERS);
            Order order = new Order(o, customerId, start.plusDays(rnd.nextInt(365)));
            List<OrderLine> lines = new ArrayList<>();
            int lineCount = 1 + rnd.nextInt(3);
            for (int i = 0; i < lineCount; i++) {
                lines.add(new OrderLine(o, products.get(rnd.nextInt(PRODUCTS)).id(), 1 + rnd.nextInt(3)));
            }
            sql.insert(new PlacedOrder(order, lines));

            List<LineDoc> docLines = lines.stream().map(l -> {
                Product p = products.get((int) l.productId() - 1);
                return new LineDoc(p.id(), p.name(), p.priceCents(), l.qty());
            }).toList();
            doc.insert(new OrderDoc(o, customerId, "customer-" + customerId, order.date(), docLines));

            String summary = "order " + o + ": " + docLines.stream().map(l -> l.qty() + " x " + l.productName())
                    .collect(Collectors.joining(", "));
            wide.put(customerId, order.date(), o, summary);
        }
        return new Stores(sql, doc, wide);
    }

    static void readTheAggregate(Stores s) {
        header("1. The designed-for query: a customer's orders with product names");
        reset(s);
        s.sql().orderSummaries(7);
        s.doc().orderSummaries(7);
        s.wide().latestOrders(7, Integer.MAX_VALUE);
        System.out.printf("relational   : %4d rows read (order + line + joined product rows)%n", s.sql().rowsRead);
        System.out.printf("document     : %4d documents read (lines and names embedded)%n", s.doc().docsRead);
        System.out.printf("wide-column  : %4d partition read, %d cells, already sorted newest first%n",
                s.wide().partitionsRead, s.wide().cellsRead);
    }

    static void renameAProduct(Stores s) {
        header("2. Rename product 3: normalized data changes in one place, denormalized copies everywhere");
        reset(s);
        s.sql().renameProduct(3, "product-3 v2");
        int rewritten = s.doc().renameProductEverywhere(3, "product-3 v2");
        System.out.printf("relational   : %d row written%n", s.sql().rowsWritten);
        System.out.printf("document     : %d documents scanned, %d rewritten%n", s.doc().docsRead, rewritten);
        System.out.println("wide-column  : summaries were written as text; rewriting them means re-deriving the table");
    }

    static void adHocQuery(Stores s) {
        header("3. Queries nobody planned: revenue per product (SQL), orders containing product-5 (wide-column)");
        reset(s);
        s.sql().revenueByProduct();
        s.wide().ordersMentioning("product-5");
        System.out.printf("relational   : answered by a scan + join, %d rows, no schema change%n", s.sql().rowsRead);
        System.out.printf("wide-column  : %d of %d partitions read (ALLOW FILTERING); the fix is a new table, products_by_order%n",
                s.wide().partitionsRead, s.wide().partitionCount());
    }

    private static void reset(Stores s) {
        s.sql().rowsRead = s.sql().rowsWritten = 0;
        s.doc().docsRead = s.doc().docsWritten = 0;
        s.wide().partitionsRead = s.wide().cellsRead = 0;
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
