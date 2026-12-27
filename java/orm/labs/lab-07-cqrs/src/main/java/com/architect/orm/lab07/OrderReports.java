package com.architect.orm.lab07;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.util.List;

/** Query side: returns records shaped for the screen and never touches a managed entity. */
public class OrderReports {

    public record OrderSummary(Long orderId, String customer, SalesOrder.Status status, long lines, BigDecimal total) {
    }

    private final EntityManagerFactory emf;

    public OrderReports(EntityManagerFactory emf) {
        this.emf = emf;
    }

    public List<OrderSummary> summaries() {
        return emf.callInTransaction(em -> em.createQuery("""
                select new com.architect.orm.lab07.OrderReports$OrderSummary(
                    o.id, o.customer, o.status, count(l), coalesce(sum(l.quantity * l.unitPrice), 0))
                from SalesOrder o left join o.lines l
                group by o.id, o.customer, o.status
                order by o.id""", OrderSummary.class).getResultList());
    }
}
