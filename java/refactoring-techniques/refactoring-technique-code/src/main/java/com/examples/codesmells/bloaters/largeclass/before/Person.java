package com.examples.codesmells.bloaters.largeclass.before;

/**
 * Smell: Large Class — Person also does the work of a telephone number and an address.
 * The field-name prefixes (office*, street, city, zip) show that other classes are hiding inside.
 */
public class Person {
    private String name;

    private String officeAreaCode;
    private String officeNumber;

    private String street;
    private String city;
    private String zip;

    public Person(String name, String officeAreaCode, String officeNumber,
                  String street, String city, String zip) {
        this.name = name;
        this.officeAreaCode = officeAreaCode;
        this.officeNumber = officeNumber;
        this.street = street;
        this.city = city;
        this.zip = zip;
    }

    public String getName() { return name; }

    public String getTelephoneNumber() {
        return "(" + officeAreaCode + ") " + officeNumber;
    }

    public String getOfficeAreaCode() { return officeAreaCode; }
    public void setOfficeAreaCode(String officeAreaCode) { this.officeAreaCode = officeAreaCode; }
    public String getOfficeNumber() { return officeNumber; }
    public void setOfficeNumber(String officeNumber) { this.officeNumber = officeNumber; }

    public String getMailingLabel() {
        return name + "\n" + street + "\n" + city + " " + zip;
    }

    public boolean isLocal(String otherCity) {
        return city.equalsIgnoreCase(otherCity);
    }

    public String getStreet() { return street; }
    public void setStreet(String street) { this.street = street; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getZip() { return zip; }
    public void setZip(String zip) { this.zip = zip; }
}
