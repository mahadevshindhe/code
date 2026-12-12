package com.examples.codesmells.couplers.incompletelibraryclass.after;

import java.time.DayOfWeek;
import java.time.LocalDate;

/**
 * Fix: Introduce Local Extension. A wrapper adds the methods LocalDate is missing, in one place.
 * (For one missing method, Introduce Foreign Method, a single static helper in the client, is enough.)
 */
public record BusinessDate(LocalDate date) {

    public boolean isBusinessDay() {
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }

    public BusinessDate nextBusinessDay() {
        LocalDate next = date.plusDays(1);
        while (!new BusinessDate(next).isBusinessDay()) {
            next = next.plusDays(1);
        }
        return new BusinessDate(next);
    }

    public BusinessDate plusBusinessDays(int days) {
        BusinessDate result = this;
        for (int i = 0; i < days; i++) {
            result = result.nextBusinessDay();
        }
        return result;
    }
}
