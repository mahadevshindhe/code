package com.designpatterns.behavioral.strategy.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiscountCalculatorTest {

    @Test
    void builtInStrategies() {
        assertEquals(10_000, new DiscountCalculator(DiscountStrategy.NONE).finalPrice(10_000));
        assertEquals(9_000, new DiscountCalculator(DiscountStrategy.MEMBER).finalPrice(10_000));
        assertEquals(8_000, new DiscountCalculator(DiscountStrategy.VIP).finalPrice(10_000));
    }

    @Test
    void newRuleIsALambda() {
        DiscountStrategy blackFriday = amount -> amount / 2;
        assertEquals(5_000, new DiscountCalculator(blackFriday).finalPrice(10_000));
    }

    @Test
    void strategyCanBeSwappedAtRuntime() {
        DiscountCalculator calculator = new DiscountCalculator(DiscountStrategy.NONE);
        calculator.setStrategy(DiscountStrategy.VIP);
        assertEquals(8_000, calculator.finalPrice(10_000));
    }
}
