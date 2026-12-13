package com.learning.neo4j.crm.domain;

import org.springframework.data.neo4j.core.schema.RelationshipId;
import org.springframework.data.neo4j.core.schema.RelationshipProperties;
import org.springframework.data.neo4j.core.schema.TargetNode;

/**
 * Relationship WITH properties: (Order)-[:CONTAINS {quantity}]->(Product).
 * In a relational schema this would be an order_line join table; in a graph the
 * quantity simply lives on the relationship.
 */
@RelationshipProperties
public class OrderLine {

    @RelationshipId
    private String id;

    private int quantity;

    @TargetNode
    private Product product;

    protected OrderLine() {
        // for Spring Data
    }

    public OrderLine(Product product, int quantity) {
        this.product = product;
        this.quantity = quantity;
    }

    public int getQuantity() { return quantity; }
    public Product getProduct() { return product; }
}
