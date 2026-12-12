package com.examples.codesmells.couplers.middleman.before;

/**
 * Smell: Middle Man — almost every method of Person just passes the call on to Department.
 * Each new Department feature needs another pass-through method here, and Person adds nothing.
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

    public String getManagerName() { return department.managerName(); }
    public String getDepartmentName() { return department.name(); }
    public double getDepartmentBudget() { return department.budget(); }
    public String getCostCenter() { return department.costCenter(); }
}
