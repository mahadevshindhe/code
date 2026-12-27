package com.architect.orm.lab05;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class Account {

    @Id
    private Long id;

    private long balance;

    @Version
    private long version;

    protected Account() {
    }

    public Account(Long id, long balance) {
        this.id = id;
        this.balance = balance;
    }

    public void deposit(long amount) {
        balance += amount;
    }

    public long getBalance() {
        return balance;
    }
}
