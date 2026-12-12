package com.examples.codesmells.bloaters.largeclass.after;

/** Extracted from Person: it owns its own data and formatting. */
public record TelephoneNumber(String areaCode, String number) {
    @Override
    public String toString() {
        return "(" + areaCode + ") " + number;
    }
}
