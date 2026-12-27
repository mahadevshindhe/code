package com.architect.orm.lab07;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;

/** Command side: load the aggregate, call a method on it, commit. */
public class OrderCommands {

    private final EntityManagerFactory emf;

    public OrderCommands(EntityManagerFactory emf) {
        this.emf = emf;
    }

    public Long create(String customer) {
        return emf.callInTransaction(em -> {
            SalesOrder order = new SalesOrder(customer);
            em.persist(order);
            return order.getId();
        });
    }

    public void addLine(Long orderId, String sku, int quantity, BigDecimal unitPrice) {
        emf.runInTransaction(em -> em.find(SalesOrder.class, orderId).addLine(sku, quantity, unitPrice));
    }

    public void confirm(Long orderId) {
        emf.runInTransaction(em -> em.find(SalesOrder.class, orderId).confirm());
    }
}
