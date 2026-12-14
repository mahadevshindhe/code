package com.example.shop.service;

import com.example.shop.domain.*;
import com.example.shop.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final ProductRepository products;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final OutboxRepository outbox;

    public OrderService(ProductRepository products, CustomerRepository customers,
                        OrderRepository orders, OutboxRepository outbox) {
        this.products = products;
        this.customers = customers;
        this.orders = orders;
        this.outbox = outbox;
    }

    /**
     * One local ACID transaction: stock, order, items and the outbox event commit or roll back together
     * (topics 96, 104). No Kafka call here: the relay publishes the outbox row later.
     */
    @Transactional
    public Long placeOrder(long customerId, long productId, int qty) {
        Product product = products.findById(productId).orElseThrow();
        if (products.decrementStock(productId, qty) == 0) {        // atomic guard, no lost update
            throw new OutOfStockException(product.getSku(), product.getStock(), qty);
        }
        PurchaseOrder order = new PurchaseOrder(customers.getReferenceById(customerId));
        order.addItem(product, qty);
        orders.save(order);
        outbox.save(new OutboxEvent("Order", order.getId(), "OrderPlaced",
                "{\"orderId\":%d,\"customerId\":%d,\"total\":%s}"
                        .formatted(order.getId(), customerId, order.getTotal().toPlainString())));
        return order.getId();
    }
}
