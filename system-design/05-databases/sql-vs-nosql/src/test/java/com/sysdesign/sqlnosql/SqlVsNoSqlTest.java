package com.sysdesign.sqlnosql;

import com.sysdesign.sqlnosql.SqlVsNoSqlDemo.Stores;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SqlVsNoSqlTest {

    @Test
    void allModelsReturnTheSameOrdersForACustomer() {
        Stores s = SqlVsNoSqlDemo.load(1);
        List<String> sql = s.sql().orderSummaries(7);
        List<String> doc = s.doc().orderSummaries(7);
        assertEquals(sql, doc);
        assertFalse(sql.isEmpty());
        long ordersInWide = s.wide().latestOrders(7, Integer.MAX_VALUE).size();
        assertEquals(sql.stream().map(l -> l.substring(0, l.indexOf(':'))).distinct().count(), ordersInWide);
    }

    @Test
    void documentReadsFewerItemsThanTheJoin() {
        Stores s = SqlVsNoSqlDemo.load(1);
        s.sql().orderSummaries(7);
        s.doc().orderSummaries(7);
        assertTrue(s.doc().docsRead < s.sql().rowsRead, "one document per order vs order + lines + products");
    }

    @Test
    void renameTouchesOneRowButManyDocuments() {
        Stores s = SqlVsNoSqlDemo.load(1);
        s.sql().rowsWritten = 0;
        s.sql().renameProduct(3, "renamed");
        assertEquals(1, s.sql().rowsWritten);
        assertTrue(s.sql().orderSummaries(7).stream().noneMatch(l -> l.endsWith("x product-3")));

        int rewritten = s.doc().renameProductEverywhere(3, "renamed");
        assertTrue(rewritten > 100, "every order that copied the name");
        assertEquals(SqlVsNoSqlDemo.ORDERS, s.doc().docsRead, "no index on product id: full scan");
    }

    @Test
    void wideColumnServesItsQueryFromOnePartitionAndScansForOthers() {
        WideColumnStore w = new WideColumnStore();
        w.put(1, LocalDate.of(2026, 1, 1), 10, "order 10: 1 x product-5");
        w.put(1, LocalDate.of(2026, 3, 1), 11, "order 11: 1 x product-50");
        w.put(2, LocalDate.of(2026, 2, 1), 12, "order 12: 2 x product-5, 1 x product-6");

        assertEquals(List.of("order 11: 1 x product-50", "order 10: 1 x product-5"), w.latestOrders(1, 5));
        assertEquals(1, w.partitionsRead);

        w.partitionsRead = 0;
        List<String> hits = w.ordersMentioning("product-5");
        assertEquals(2, hits.size(), "matches product-5 but not product-50");
        assertEquals(2, w.partitionsRead, "every partition");
    }

    @Test
    void sqlAnswersAdHocAggregates() {
        RelationalStore sql = new RelationalStore();
        sql.insert(new Model.Product(1, "pen", 100));
        sql.insert(new Model.Customer(1, "ann"));
        sql.insert(new Model.PlacedOrder(new Model.Order(1, 1, LocalDate.of(2026, 1, 1)),
                List.of(new Model.OrderLine(1, 1, 3))));
        assertEquals(Map.of("pen", 300L), sql.revenueByProduct());
    }
}
