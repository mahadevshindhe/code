package com.designpatterns.behavioral.strategy.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiscountCalculatorTest {

    private final DiscountCalculator calculator = new DiscountCalculator();

    @Test
    void rulesAreBranches() {
        assertEquals(10_000, calculator.finalPrice("regular", 10_000));
        assertEquals(9_000, calculator.finalPrice("member", 10_000));
        assertEquals(8_000, calculator.finalPrice("vip", 10_000));
    }

    @Test
    void problem_newRuleNeedsAnEdit() {
        assertThrows(IllegalArgumentException.class, () -> calculator.finalPrice("black-friday", 10_000));
    }
}
