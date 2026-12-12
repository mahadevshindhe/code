package com.examples.codesmells.changepreventers.parallelinheritance.before;

/**
 * Smell: Parallel Inheritance Hierarchies — every Employee subclass needs a matching
 * EmployeeReport subclass (see EmployeeReport). Adding Manager means adding ManagerReport too,
 * and extending the instanceof chain in EmployeeReport.forEmployee.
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

    public static class Engineer extends Employee {
        private final String primaryLanguage;

        public Engineer(String name, double salary, String primaryLanguage) {
            super(name, salary);
            this.primaryLanguage = primaryLanguage;
        }

        public String getPrimaryLanguage() { return primaryLanguage; }
    }

    public static class Salesman extends Employee {
        private final double commission;

        public Salesman(String name, double salary, double commission) {
            super(name, salary);
            this.commission = commission;
        }

        public double getCommission() { return commission; }
    }
}
