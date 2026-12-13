package com.learning.neo4j.crm.domain;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Relationship;
import org.springframework.data.neo4j.core.support.UUIDStringGenerator;

/** (:Product)-[:BELONGS_TO]->(:Category) */
@Node("Product")
public class Product {

    @Id
    @GeneratedValue(UUIDStringGenerator.class)
    private String id;
    private String sku;
    private String name;
    // shortcut: double keeps the lab simple; store money as long minor units (cents) in production.
    private double price;

    @Relationship(type = "BELONGS_TO")
    private Category category;

    protected Product() {
        // for Spring Data
    }

    public Product(String sku, String name, double price, Category category) {
        this.sku = sku;
        this.name = name;
        this.price = price;
        this.category = category;
    }

    public String getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public double getPrice() { return price; }
    public Category getCategory() { return category; }
}
