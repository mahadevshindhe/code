package com.sysdesign.eda;

import java.util.List;

/**
 * An event-sourced aggregate. State is never stored, only derived: replay the stream through
 * {@link #apply}. Commands validate against current state and return new events; they never mutate.
 */
public final class BankAccount {

    public sealed interface Event permits Opened, Deposited, Withdrawn {
    }

    public record Opened(String accountId, String owner) implements Event {
    }

    public record Deposited(String accountId, long cents) implements Event {
    }

    public record Withdrawn(String accountId, long cents) implements Event {
    }

    private String id;
    private long balance;
    private int version;

    public static BankAccount replay(List<Object> history) {
        BankAccount acc = new BankAccount();
        history.forEach(e -> acc.apply((Event) e));
        return acc;
    }

    private void apply(Event e) {
        switch (e) {
            case Opened o -> id = o.accountId();
            case Deposited d -> balance += d.cents();
            case Withdrawn w -> balance -= w.cents();
        }
        version++;
    }

    public List<Event> deposit(long cents) {
        if (cents <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        return List.of(new Deposited(id, cents));
    }

    public List<Event> withdraw(long cents) {
        if (cents > balance) {
            throw new IllegalStateException("insufficient funds: balance " + balance + ", requested " + cents);
        }
        return List.of(new Withdrawn(id, cents));
    }

    public long balance() {
        return balance;
    }

    /** The version this state was built from: pass it as expectedVersion when appending. */
    public int version() {
        return version;
    }
}
