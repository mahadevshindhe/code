package com.examples.codesmells.changepreventers.parallelinheritance.before;

/** The second hierarchy. It mirrors Employee one class for one class. */
public abstract class EmployeeReport {

    public abstract String render();

    public static EmployeeReport forEmployee(Employee e) {
        if (e instanceof Employee.Engineer eng) {
            return new EngineerReport(eng);
        } else if (e instanceof Employee.Salesman s) {
            return new SalesmanReport(s);
        }
        throw new IllegalArgumentException("No report for " + e.getClass());
    }

    public static class EngineerReport extends EmployeeReport {
        private final Employee.Engineer engineer;

        public EngineerReport(Employee.Engineer engineer) { this.engineer = engineer; }

        @Override
        public String render() {
            return engineer.getName() + " (engineer, " + engineer.getPrimaryLanguage() + "): " + engineer.getSalary();
        }
    }

    public static class SalesmanReport extends EmployeeReport {
        private final Employee.Salesman salesman;

        public SalesmanReport(Employee.Salesman salesman) { this.salesman = salesman; }

        @Override
        public String render() {
            return salesman.getName() + " (sales): " + (salesman.getSalary() + salesman.getCommission());
        }
    }
}
