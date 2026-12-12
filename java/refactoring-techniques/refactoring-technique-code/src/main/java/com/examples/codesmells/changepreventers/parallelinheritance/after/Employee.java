package com.examples.codesmells.changepreventers.parallelinheritance.after;

/**
 * Fix: Move Method, then Move Field. Each report's render() moves into the Employee subclass it
 * mirrored, and the report hierarchy is deleted. Adding a Manager is now one class, and the
 * compiler forces it to implement report().
 */
public abstract class Employee {
    private final String name;
    private final double salary;

    protected Employee(String name, double salary) {
        this.name = name;
        this.salary = salary;
    }

    public String getName() { return name; }
    public double getSalary() { return salary; }

    public abstract String report();

    public static class Engineer extends Employee {
        private final String primaryLanguage;

        public Engineer(String name, double salary, String primaryLanguage) {
            super(name, salary);
            this.primaryLanguage = primaryLanguage;
        }

        @Override
        public String report() {
            return getName() + " (engineer, " + primaryLanguage + "): " + getSalary();
        }
    }

    public static class Salesman extends Employee {
        private final double commission;

        public Salesman(String name, double salary, double commission) {
            super(name, salary);
            this.commission = commission;
        }

        @Override
        public String report() {
            return getName() + " (sales): " + (getSalary() + commission);
        }
    }
}
