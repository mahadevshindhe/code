package com.examples.codesmells.couplers.messagechains.after;

/**
 * Fix: Hide Delegate. Customer offers accountManagerEmail(), so clients ask the customer directly
 * and no longer need to know how the data is reached. Hide only what callers actually need;
 * hiding everything leads to the Middle Man smell.
 */
public class InvoiceMailer {

    public record Manager(String name, String email) {}
    public record Account(String number, Manager manager) {}

    public record Customer(String name, Account account) {
        public String accountManagerEmail() {
            return account.manager().email();
        }
    }

    public String ccLine(Customer customer) {
        return "cc: " + customer.accountManagerEmail();
    }
}
