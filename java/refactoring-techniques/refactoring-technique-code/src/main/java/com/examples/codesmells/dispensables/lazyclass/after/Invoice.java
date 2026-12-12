package com.examples.codesmells.dispensables.lazyclass.after;

/**
 * Fix: Inline Class. TaxApplier's only behavior moves into its only user, and TaxApplier is deleted.
 * (Collapse Hierarchy is the equivalent fix when the lazy class is a subclass.)
 */
public class Invoice {
    private static final double TAX_RATE = 0.2;
    private final double net;

    public Invoice(double net) {
        this.net = net;
    }

    public double gross() {
        return net * (1 + TAX_RATE);
    }
}
