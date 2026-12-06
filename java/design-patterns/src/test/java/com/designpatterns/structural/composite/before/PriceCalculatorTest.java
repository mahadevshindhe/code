package com.designpatterns.structural.composite.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PriceCalculatorTest {

    private final PriceCalculator calculator = new PriceCalculator();

    @Test
    void walksTheTreeWithTypeChecks() {
        Box order = new Box().add(new Product("phone", 500)).add(new Box().add(new Product("charger", 20)));
        assertEquals(520, calculator.total(order));
    }

    @Test
    void problem_anythingCanBePutInABox() {
        Box box = new Box().add("not an item");
        assertThrows(IllegalArgumentException.class, () -> calculator.total(box));
    }
}
