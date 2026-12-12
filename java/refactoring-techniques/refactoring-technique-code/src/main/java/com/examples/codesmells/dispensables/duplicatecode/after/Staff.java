package com.examples.codesmells.dispensables.duplicatecode.after;

/**
 * Fix: Extract Superclass, then Pull Up Method (in the Form Template Method style). The shared
 * payslip code exists once, and each subclass supplies only what differs: how gross pay is calculated.
 */
public class Staff {

    public abstract static class Worker {
        private static final double TAX_RATE = 0.2;
        private final String name;

        protected Worker(String name) {
            this.name = name;
        }

        protected abstract double grossPay();

        public String payslip() {
            double gross = grossPay();
            double tax = gross * TAX_RATE;
            return "Payslip for " + name + "\n gross: " + gross + "\n tax: " + tax + "\n net: " + (gross - tax);
        }
    }

    public static class FullTimeEmployee extends Worker {
        private final double monthlyPay;

        public FullTimeEmployee(String name, double monthlyPay) {
            super(name);
            this.monthlyPay = monthlyPay;
        }

        @Override
        protected double grossPay() { return monthlyPay; }
    }

    public static class Contractor extends Worker {
        private final double hourlyRate;
        private final int hours;

        public Contractor(String name, double hourlyRate, int hours) {
            super(name);
            this.hourlyRate = hourlyRate;
            this.hours = hours;
        }

        @Override
        protected double grossPay() { return hourlyRate * hours; }
    }
}
