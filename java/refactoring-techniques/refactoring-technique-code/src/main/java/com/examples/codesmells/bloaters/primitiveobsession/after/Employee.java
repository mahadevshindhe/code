package com.examples.codesmells.bloaters.primitiveobsession.after;

/**
 * Fix: the primitives are replaced by small types (EmployeeType, Money, Email).
 * The switch is gone, and the types themselves enforce the rules.
 */
public class Employee {
    private final String name;
    private final EmployeeType type;
    private final Money salary;
    private final Email email;

    public Employee(String name, EmployeeType type, Money salary, Email email) {
        this.name = name;
        this.type = type;
        this.salary = salary;
        this.email = email;
    }

    public Money bonus() {
        return salary.times(type.bonusRate());
    }

    public String bonusText() {
        return name + " gets " + bonus() + " (mail: " + email + ")";
    }
}
