package com.examples.codesmells.bloaters.longparameterlist.after;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Introduce Parameter Object: two dates that always travel together, with their rule checked in one place. */
public record DateRange(LocalDate start, LocalDate end) {
    public DateRange {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end must be after start");
        }
    }

    public long nights() {
        return ChronoUnit.DAYS.between(start, end);
    }
}
