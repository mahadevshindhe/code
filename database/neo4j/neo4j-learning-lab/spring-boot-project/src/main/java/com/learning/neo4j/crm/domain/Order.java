package com.learning.neo4j.crm.domain;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Relationship;
import org.springframework.data.neo4j.core.support.UUIDStringGenerator;

import java.time.Instant;
import java.util.List;

/**
 * (:Customer)-[:PLACED]->(:Order)-[:CONTAINS {quantity}]->(:Product)
 * <p>
 * PLACED is mapped from the Order side (INCOMING) so that loading a Customer never
 * loads its whole order history.
 */
@Node("Order")
public class Order {

    @Id
    @GeneratedValue(UUIDStringGenerator.class)
    private String id;

    private Instant orderedAt;

    @Relationship(type = "PLACED", direction = Relationship.Direction.INCOMING)
    private Customer customer;

    @Relationship(type = "CONTAINS")
    private List<OrderLine> lines;

    protected Order() {
        // for Spring Data
    }

    public Order(Customer customer, List<OrderLine> lines, Instant orderedAt) {
        this.customer = customer;
        this.lines = lines;
        this.orderedAt = orderedAt;
    }

    public String getId() { return id; }
    public Instant getOrderedAt() { return orderedAt; }
    public Customer getCustomer() { return customer; }
    public List<OrderLine> getLines() { return lines; }
}
