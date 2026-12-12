package com.examples.codesmells.couplers.messagechains.before;

/**
 * Smell: Message Chains — the client walks customer -> account -> manager -> email.
 * InvoiceMailer now depends on the whole path, so restructuring any link breaks it.
 */
public class InvoiceMailer {

    public record Manager(String name, String email) {}
    public record Account(String number, Manager manager) {}
    public record Customer(String name, Account account) {}

    public String ccLine(Customer customer) {
        return "cc: " + customer.account().manager().email();
    }
}
