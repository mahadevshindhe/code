package com.learning.neo4j.crm.domain;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.support.UUIDStringGenerator;

/** (:Address) node. Reached from a customer via (Customer)-[:LIVES_AT]->(Address). */
@Node("Address")
public class Address {

    @Id
    @GeneratedValue(UUIDStringGenerator.class)
    private String id;
    private String street;
    private String city;
    private String country;

    protected Address() {
        // for Spring Data
    }

    public Address(String street, String city, String country) {
        this.street = street;
        this.city = city;
        this.country = country;
    }

    public String getId() { return id; }
    public String getStreet() { return street; }
    public String getCity() { return city; }
    public String getCountry() { return country; }

    public void update(String street, String city, String country) {
        this.street = street;
        this.city = city;
        this.country = country;
    }
}
