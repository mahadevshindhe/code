package com.examples.codesmells.bloaters.longparameterlist.before;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Smell: Long Parameter List — eight parameters, several of the same type, so swapping two of them
 * at a call site still compiles. The caller also takes the customer apart field by field, and
 * works out nightlyRate even though the service could get it itself.
 */
public class BookingService {

    public record Customer(String name, String email, String phone, boolean vip) {}

    public String createBooking(String customerName, String customerEmail, String customerPhone,
                                boolean vip, LocalDate checkIn, LocalDate checkOut,
                                int guests, double nightlyRate) {
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        double total = nights * nightlyRate * (vip ? 0.9 : 1.0);
        return "Booking for " + customerName + " <" + customerEmail + ", " + customerPhone + "> "
                + guests + " guests, " + nights + " nights, total " + total;
    }

    // Caller: unpacks the object and computes a value the service could look up itself.
    public String bookFor(Customer c, LocalDate in, LocalDate out, int guests) {
        double rate = RateTable.nightlyRate(in);
        return createBooking(c.name(), c.email(), c.phone(), c.vip(), in, out, guests, rate);
    }

    static class RateTable {
        static double nightlyRate(LocalDate date) {
            return date.getMonthValue() >= 6 && date.getMonthValue() <= 8 ? 150.0 : 100.0;
        }
    }
}
