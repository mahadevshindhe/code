package com.examples.codesmells.changepreventers.divergentchange.after;

/**
 * Fix: Extract Class. Presentation is one of the reasons the original class changed, so it now
 * lives here and changes only when the output formats change.
 */
public class ProductFormatter {
    public String toHtml(Product p) {
        return "<tr><td>" + p.name() + "</td><td>" + p.priceWithTax() + "</td></tr>";
    }

    public String toCsv(Product p) {
        return p.name() + "," + p.category() + "," + p.priceWithTax();
    }
}
