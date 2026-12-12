package com.examples.codesmells.changepreventers.divergentchange.before;

/**
 * Smell: Divergent Change — one class gets edited for unrelated reasons:
 *  - the tax rules change, so priceWithTax changes;
 *  - a new output format is needed, so toHtml and toCsv change;
 *  - the database table changes, so insertSql and its parameters change.
 * Three teams end up editing, and merging, the same file.
 */
public class Product {
    private final String name;
    private final String category;
    private final double price;

    public Product(String name, String category, double price) {
        this.name = name;
        this.category = category;
        this.price = price;
    }

    // Reason to change #1: tax rules
    public double priceWithTax() {
        double rate = category.equals("food") ? 0.05 : 0.18;
        return price * (1 + rate);
    }

    // Reason to change #2: presentation
    public String toHtml() {
        return "<tr><td>" + name + "</td><td>" + priceWithTax() + "</td></tr>";
    }

    public String toCsv() {
        return name + "," + category + "," + priceWithTax();
    }

    // Reason to change #3: persistence
    public String insertSql() {
        return "INSERT INTO product (name, category, price) VALUES (?, ?, ?)";
    }

    public Object[] insertParams() {
        return new Object[] {name, category, price};
    }
}
