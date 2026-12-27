package com.architect.orm.lab05;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Job {

    @Id
    private Long id;

    private boolean done;

    protected Job() {
    }

    public Job(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }

    public void complete() {
        done = true;
    }
}
