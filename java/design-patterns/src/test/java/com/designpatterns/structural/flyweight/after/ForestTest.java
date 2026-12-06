package com.designpatterns.structural.flyweight.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ForestTest {

    @Test
    void treesShareTexturesPerType() {
        Forest forest = new Forest();
        for (int i = 0; i < 1000; i++) {
            forest.plantTree(i, i, i % 2 == 0 ? "Oak" : "Pine", "green");
        }
        assertEquals(1000, forest.treeCount());
        assertEquals(2, forest.textureCount());
    }

    @Test
    void factoryReturnsCachedFlyweights() {
        TreeFactory factory = new TreeFactory();
        assertSame(factory.get("Oak", "green"), factory.get("Oak", "green"));
        assertNotSame(factory.get("Oak", "green"), factory.get("Oak", "red"));
        assertEquals(2, factory.typeCount());
    }

    @Test
    void extrinsicStateIsSuppliedPerTree() {
        Forest forest = new Forest();
        forest.plantTree(1, 2, "Oak", "green");
        assertEquals("green Oak at (1,2)", forest.draw().get(0));
    }
}
