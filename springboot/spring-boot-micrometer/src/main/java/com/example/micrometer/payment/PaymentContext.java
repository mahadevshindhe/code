package com.example.micrometer.payment;

import io.micrometer.observation.Observation;

import java.math.BigDecimal;

/** Custom observation context: carries domain data from the instrumented code to conventions and handlers. */
public class PaymentContext extends Observation.Context {

    private final String method;
    private final BigDecimal amount;
    private String outcome = "unknown";

    public PaymentContext(String method, BigDecimal amount) {
        this.method = method;
        this.amount = amount;
    }

    public String getMethod() {
        return method;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getOutcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }
}
