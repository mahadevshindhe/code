package com.learning.neo4j.crm.domain;

import org.springframework.data.annotation.Version;
import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Relationship;
import org.springframework.data.neo4j.core.support.UUIDStringGenerator;

/**
 * (:Customer) node.
 * <p>
 * Design note: FRIEND_OF and PLACED are deliberately NOT mapped as fields. Mapping a
 * self-referencing FRIEND_OF collection would make every load pull the whole friend
 * network into memory, and every save rewrite it. Graph-heavy relationships are handled
 * with targeted Cypher in {@code CustomerRepository} / {@code CustomerGraphService} instead.
 * SDN only touches relationship types that are mapped, so saving a Customer never deletes
 * FRIEND_OF or PLACED relationships.
 */
@Node("Customer")
public class Customer {

    @Id
    @GeneratedValue(UUIDStringGenerator.class)
    private String id;

    private String name;
    private String email;

    /** Optimistic locking: SDN increments it on save and fails if someone else saved first. */
    @Version
    private Long version;

    @Relationship(type = "LIVES_AT", direction = Relationship.Direction.OUTGOING)
    private Address address;

    protected Customer() {
        // for Spring Data
    }

    public Customer(String name, String email, Address address) {
        this.name = name;
        this.email = email;
        this.address = address;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public Long getVersion() { return version; }
    public Address getAddress() { return address; }

    public void rename(String name, String email) {
        this.name = name;
        this.email = email;
    }

    public void moveTo(Address address) {
        this.address = address;
    }
}
