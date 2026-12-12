package com.examples.codesmells.couplers.inappropriateintimacy.after;

import java.util.List;

/** Student no longer touches Course's internals. It uses only Course's public methods. */
public record Student(String name) {
    public int creditsTaken(List<Course> catalog) {
        return (int) catalog.stream().filter(c -> c.isEnrolled(this)).count() * Course.CREDITS;
    }
}
