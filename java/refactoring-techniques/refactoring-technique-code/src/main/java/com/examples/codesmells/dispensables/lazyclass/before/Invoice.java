package com.examples.codesmells.dispensables.lazyclass.before;

public class Invoice {
    private final double net;
    private final TaxApplier taxApplier = new TaxApplier();

    public Invoice(double net) {
        this.net = net;
    }

    public double gross() {
        return taxApplier.apply(net);
    }
}
