package com.examples.codesmells.couplers.incompletelibraryclass.before;

import java.time.DayOfWeek;
import java.time.LocalDate;

/**
 * Smell: Incomplete Library Class — LocalDate has no "business day" logic, and we can't add it.
 * So the weekend-skipping loop is copied into every class that needs it.
 */
public class PaymentScheduler {

    public LocalDate dueDate(LocalDate invoiceDate, int businessDays) {
        LocalDate date = invoiceDate;
        int added = 0;
        while (added < businessDays) {
            date = date.plusDays(1);
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                added++;
            }
        }
        return date;
    }

    public LocalDate nextPaymentRun(LocalDate today) {
        LocalDate date = today.plusDays(1);
        while (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            date = date.plusDays(1);
        }
        return date;
    }
}
