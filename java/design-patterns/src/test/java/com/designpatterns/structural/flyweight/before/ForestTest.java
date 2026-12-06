package com.designpatterns.structural.flyweight.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ForestTest {

    @Test
    void problem_everyTreeHoldsItsOwnTexture() {
        Forest forest = new Forest();
        for (int i = 0; i < 1000; i++) {
            forest.plantTree(i, i, i % 2 == 0 ? "Oak" : "Pine", "green");
        }
        assertEquals(1000, forest.treeCount());
        assertEquals(1000, forest.textureCount());
    }
}
