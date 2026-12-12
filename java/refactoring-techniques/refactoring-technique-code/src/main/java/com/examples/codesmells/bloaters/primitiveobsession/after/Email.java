package com.examples.codesmells.bloaters.primitiveobsession.after;

/** Replace Data Value with Object: an Email is checked once, when it is created. */
public record Email(String value) {
    public Email {
        // shortcut: only checks for "@", replace with a real check if emails must be deliverable
        if (value == null || !value.contains("@")) {
            throw new IllegalArgumentException("Invalid email: " + value);
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
