package com.designpatterns.creational.builder.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HouseTest {

    @Test
    void telescopingConstructorBuildsAHouse() {
        House house = new House(4, 2, 6, true, false, true);
        assertTrue(house.hasGarage());
        assertTrue(house.hasGarden());
    }

    @Test
    void problem_positionalArgumentsAreEasyToMixUp() {
        // Meant "pool, no garden" but swapped the booleans: compiles fine, wrong house.
        House house = new House(4, 2, 6, false, false, true);
        assertFalse(house.hasPool());
    }

    @Test
    void problem_invalidHousesAreAccepted() {
        House noDoors = new House(4, 0, 0);
        assertEquals(0, noDoors.doors());
    }
}
