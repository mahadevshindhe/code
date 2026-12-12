package com.examples.codesmells.bloaters.longparameterlist.after;

import java.time.LocalDate;

/**
 * Fix, using three refactorings:
 *  - Preserve Whole Object: pass the Customer instead of its four fields;
 *  - Introduce Parameter Object: checkIn and checkOut become a DateRange;
 *  - Replace Parameter with Method Call: the service looks up nightlyRate itself.
 * Eight parameters are now three.
 */
public class BookingService {

    public record Customer(String name, String email, String phone, boolean vip) {}

    public String createBooking(Customer customer, DateRange stay, int guests) {
        double nightlyRate = RateTable.nightlyRate(stay.start());
        double total = stay.nights() * nightlyRate * (customer.vip() ? 0.9 : 1.0);
        return "Booking for " + customer.name() + " <" + customer.email() + ", " + customer.phone() + "> "
                + guests + " guests, " + stay.nights() + " nights, total " + total;
    }

    static class RateTable {
        static double nightlyRate(LocalDate date) {
            return date.getMonthValue() >= 6 && date.getMonthValue() <= 8 ? 150.0 : 100.0;
        }
    }
}
