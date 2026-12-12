package com.examples.codesmells.bloaters.largeclass.after;

/** Extracted from Person, together with the behavior that uses only address fields. */
public record Address(String street, String city, String zip) {
    public boolean isIn(String otherCity) {
        return city.equalsIgnoreCase(otherCity);
    }

    public String label() {
        return street + "\n" + city + " " + zip;
    }
}
