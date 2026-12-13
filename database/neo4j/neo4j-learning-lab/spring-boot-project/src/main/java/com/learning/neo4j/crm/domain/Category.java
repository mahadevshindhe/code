package com.learning.neo4j.crm.domain;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.support.UUIDStringGenerator;

/** (:Category) node, unique by name. */
@Node("Category")
public class Category {

    @Id
    @GeneratedValue(UUIDStringGenerator.class)
    private String id;
    private String name;

    protected Category() {
        // for Spring Data
    }

    public Category(String name) {
        this.name = name;
    }

    public String getId() { return id; }
    public String getName() { return name; }
}
