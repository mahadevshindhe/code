package com.examples.codesmells.dispensables.dataclass.before;

import java.util.ArrayList;
import java.util.List;

/**
 * Smell: Data Class — only fields, getters and setters. Its rules live elsewhere (see OrderService),
 * and anyone can put it into an invalid state, for example by changing the list it hands out.
 */
public class Order {
    private List<Double> linePrices = new ArrayList<>();
    private String status;

    public List<Double> getLinePrices() { return linePrices; }
    public void setLinePrices(List<Double> linePrices) { this.linePrices = linePrices; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
