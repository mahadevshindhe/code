package com.designpatterns.structural.adapter.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CheckoutServiceTest {

    private final CheckoutService service = new CheckoutService();

    @Test
    void businessCodeConvertsForEachApi() {
        assertEquals("Paid $12.50", service.checkout("modern", 12.5));
        assertEquals("LEGACY OK 1250 USD", service.checkout("legacy", 12.5));
    }

    @Test
    void problem_newProviderMeansEditingCheckout() {
        assertThrows(IllegalArgumentException.class, () -> service.checkout("stripe", 1));
    }
}
