package com.examples.codesmells.bloaters.primitiveobsession.before;

/**
 * Smell: Primitive Obsession
 *  - an int "type code" with constants stands in for a real type: any int compiles, so 42 is accepted;
 *  - salary is a bare double plus a separate currency String, and nothing stops you adding USD to EUR;
 *  - email is a raw String that is never validated.
 */
public class Employee {
    public static final int ENGINEER = 0;
    public static final int SALESMAN = 1;
    public static final int MANAGER = 2;

    private final String name;
    private final int type;
    private final double salary;
    private final String currency;
    private final String email;

    public Employee(String name, int type, double salary, String currency, String email) {
        this.name = name;
        this.type = type;
        this.salary = salary;
        this.currency = currency;
        this.email = email;
    }

    public double bonus() {
        switch (type) {
            case ENGINEER: return salary * 0.10;
            case SALESMAN: return salary * 0.20;
            case MANAGER:  return salary * 0.30;
            default: throw new IllegalStateException("Unknown type " + type);
        }
    }

    public String bonusText() {
        return name + " gets " + bonus() + " " + currency + " (mail: " + email + ")";
    }
}
