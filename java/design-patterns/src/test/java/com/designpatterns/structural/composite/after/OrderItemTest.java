package com.designpatterns.structural.composite.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrderItemTest {

    @Test
    void leavesAndBoxesAreTreatedUniformly() {
        OrderItem order = new Box()
                .add(new Product("phone", 500))
                .add(new Box()
                        .add(new Product("charger", 20))
                        .add(new Box().add(new Product("cable", 5))));
        assertEquals(525, order.price());
    }

    @Test
    void emptyBoxCostsNothing() {
        assertEquals(0, new Box().price());
    }
}
