package com.examples.codesmells.bloaters.largeclass.after;

/**
 * Fix: Extract Class — the telephone and address responsibilities move into their own classes.
 * Person is left with only what is specific to a person and hands the rest to those classes.
 */
public class Person {
    private final String name;
    private TelephoneNumber officePhone;
    private Address address;

    public Person(String name, TelephoneNumber officePhone, Address address) {
        this.name = name;
        this.officePhone = officePhone;
        this.address = address;
    }

    public String getName() { return name; }

    public TelephoneNumber getOfficePhone() { return officePhone; }
    public void setOfficePhone(TelephoneNumber officePhone) { this.officePhone = officePhone; }

    public Address getAddress() { return address; }
    public void setAddress(Address address) { this.address = address; }

    public String getMailingLabel() {
        return name + "\n" + address.label();
    }

    public boolean isLocal(String otherCity) {
        return address.isIn(otherCity);
    }
}
