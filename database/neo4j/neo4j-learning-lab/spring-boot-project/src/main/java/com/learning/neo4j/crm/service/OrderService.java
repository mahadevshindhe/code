package com.learning.neo4j.crm.service;

import com.learning.neo4j.crm.domain.Order;
import com.learning.neo4j.crm.domain.OrderLine;
import com.learning.neo4j.crm.dto.ProductDtos.OrderRequest;
import com.learning.neo4j.crm.dto.ProductDtos.OrderResponse;
import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.repository.OrderRepository;
import com.learning.neo4j.crm.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Placing an order touches several nodes and relationships. @Transactional makes it atomic:
 * if any product is missing the NotFoundException rolls back everything, so no half-built
 * order (an Order node without lines) is ever committed.
 */
@Service
public class OrderService {

    private final OrderRepository orders;
    private final ProductRepository products;
    private final CustomerService customerService;

    public OrderService(OrderRepository orders, ProductRepository products, CustomerService customerService) {
        this.orders = orders;
        this.products = products;
        this.customerService = customerService;
    }

    @Transactional
    public OrderResponse place(OrderRequest request) {
        var customer = customerService.load(request.customerId());
        List<OrderLine> lines = request.items().stream()
                .map(item -> new OrderLine(
                        products.findById(item.productId())
                                .orElseThrow(() -> new NotFoundException("Product", item.productId())),
                        item.quantity()))
                .toList();
        return OrderResponse.from(orders.save(new Order(customer, lines, Instant.now())));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(String id) {
        return OrderResponse.from(orders.findById(id).orElseThrow(() -> new NotFoundException("Order", id)));
    }
}
