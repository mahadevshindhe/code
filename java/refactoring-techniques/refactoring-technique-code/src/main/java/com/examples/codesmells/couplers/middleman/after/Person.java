package com.examples.codesmells.couplers.middleman.after;

/**
 * Fix: Remove Middle Man. Expose the Department and let clients call it directly
 * ({@code person.department().managerName()}). This is the reverse of Hide Delegate. Keep a
 * delegating method only where hiding the delegate really helps callers.
 */
public class Person {

    public record Department(String name, String managerName, double budget, String costCenter) {}

    private final String name;
    private final Department department;

    public Person(String name, Department department) {
        this.name = name;
        this.department = department;
    }

    public String getName() { return name; }

    public Department department() { return department; }
}
