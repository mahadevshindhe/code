package com.example.shop.service;

import com.example.shop.domain.*;
import com.example.shop.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestrated saga (topic 105): each step is its own local transaction; the remote payment call runs
 * OUTSIDE any transaction; a failure triggers compensating transactions instead of a rollback.
 */
@Service
public class PlaceOrderSaga {
    public enum Outcome { PAID, CANCELLED }

    private final OrderService orderService;
    private final OrderRepository orders;
    private final ProductRepository products;
    private final PaymentRepository payments;
    private final OutboxRepository outbox;
    private final TransactionTemplate tx;

    public PlaceOrderSaga(OrderService orderService, OrderRepository orders, ProductRepository products,
                          PaymentRepository payments, OutboxRepository outbox, TransactionTemplate tx) {
        this.orderService = orderService;
        this.orders = orders;
        this.products = products;
        this.payments = payments;
        this.outbox = outbox;
        this.tx = tx;
    }

    public Outcome run(long customerId, long productId, int qty, PaymentGateway gateway) {
        // T1: reserve stock + create order (status NEW acts as the saga's semantic lock)
        long orderId = orderService.placeOrder(customerId, productId, qty);
        var total = tx.execute(s -> orders.findById(orderId).orElseThrow().getTotal());

        try {
            gateway.charge(orderId, total);                                // remote call, no transaction open
        } catch (PaymentGateway.PaymentDeclined declined) {
            // C1: compensate T1 (semantic undo: release stock, cancel order, tell the world)
            tx.executeWithoutResult(s -> {
                PurchaseOrder order = orders.findById(orderId).orElseThrow();
                order.setStatus(OrderStatus.CANCELLED);
                products.incrementStock(productId, qty);
                payments.save(new Payment(orderId, total, "DECLINED"));
                outbox.save(new OutboxEvent("Order", orderId, "OrderCancelled",
                        "{\"orderId\":%d,\"reason\":\"payment declined\"}".formatted(orderId)));
            });
            return Outcome.CANCELLED;
        }

        // T2: record the successful step
        tx.executeWithoutResult(s -> {
            orders.findById(orderId).orElseThrow().setStatus(OrderStatus.PAID);
            payments.save(new Payment(orderId, total, "CAPTURED"));
            outbox.save(new OutboxEvent("Order", orderId, "OrderPaid", "{\"orderId\":%d}".formatted(orderId)));
        });
        return Outcome.PAID;
    }
}
