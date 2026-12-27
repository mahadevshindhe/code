package com.architect.orm.lab06;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;

/** One sequence call reserves 50 ids, so ids are known before the insert and inserts can be batched. */
@Entity
public class SequenceEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequence_event")
    @SequenceGenerator(name = "sequence_event", allocationSize = 50)
    private Long id;

    private String payload;

    protected SequenceEvent() {
    }

    public SequenceEvent(String payload) {
        this.payload = payload;
    }
}
