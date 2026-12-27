package com.architect.orm.lab06;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** The id exists only after the insert has run, so Hibernate cannot batch these inserts. */
@Entity
public class IdentityEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String payload;

    protected IdentityEvent() {
    }

    public IdentityEvent(String payload) {
        this.payload = payload;
    }
}
