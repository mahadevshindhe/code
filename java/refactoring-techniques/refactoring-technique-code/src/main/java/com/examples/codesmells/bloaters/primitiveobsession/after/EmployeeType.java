package com.examples.codesmells.bloaters.primitiveobsession.after;

/** Replace Type Code with Class (an enum): invalid types no longer compile, and each type carries its own data. */
public enum EmployeeType {
    ENGINEER(0.10),
    SALESMAN(0.20),
    MANAGER(0.30);

    private final double bonusRate;

    EmployeeType(double bonusRate) {
        this.bonusRate = bonusRate;
    }

    public double bonusRate() {
        return bonusRate;
    }
}
