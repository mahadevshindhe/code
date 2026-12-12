package com.examples.codesmells.dispensables.duplicatecode.before;

/**
 * Smell: Duplicate Code — two sibling classes repeat the same payslip method word for word.
 * A fix in one copy is easily forgotten in the other.
 */
public class Staff {

    public static class FullTimeEmployee {
        private final String name;
        private final double monthlyPay;

        public FullTimeEmployee(String name, double monthlyPay) {
            this.name = name;
            this.monthlyPay = monthlyPay;
        }

        public String payslip() {
            double tax = monthlyPay * 0.2;
            double net = monthlyPay - tax;
            return "Payslip for " + name + "\n gross: " + monthlyPay + "\n tax: " + tax + "\n net: " + net;
        }
    }

    public static class Contractor {
        private final String name;
        private final double hourlyRate;
        private final int hours;

        public Contractor(String name, double hourlyRate, int hours) {
            this.name = name;
            this.hourlyRate = hourlyRate;
            this.hours = hours;
        }

        public String payslip() {
            double gross = hourlyRate * hours;
            double tax = gross * 0.2;
            double net = gross - tax;
            return "Payslip for " + name + "\n gross: " + gross + "\n tax: " + tax + "\n net: " + net;
        }
    }
}
