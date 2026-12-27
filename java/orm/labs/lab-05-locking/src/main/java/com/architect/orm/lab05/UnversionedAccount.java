package com.architect.orm.lab05;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Deliberately unsafe: no @Version, so concurrent read-modify-write loses updates. */
@Entity
public class UnversionedAccount {

    @Id
    private Long id;

    private long balance;

    protected UnversionedAccount() {
    }

    public UnversionedAccount(Long id, long balance) {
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
