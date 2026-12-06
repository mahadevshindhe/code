package com.designpatterns.creational.builder.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HouseTest {

    @Test
    void builderNamesEachPart() {
        House house = House.builder().doors(2).windows(6).withGarage().withPool().build();
        assertEquals(4, house.walls());
        assertEquals(2, house.doors());
        assertEquals(6, house.windows());
        assertTrue(house.hasGarage());
        assertTrue(house.hasPool());
        assertFalse(house.hasGarden());
    }

    @Test
    void defaultsApplyForUnsetParts() {
        House house = House.builder().build();
        assertEquals(4, house.walls());
        assertEquals(1, house.doors());
    }

    @Test
    void buildValidatesTheResult() {
        assertThrows(IllegalStateException.class, () -> House.builder().doors(0).build());
        assertThrows(IllegalStateException.class, () -> House.builder().walls(2).build());
    }
}
