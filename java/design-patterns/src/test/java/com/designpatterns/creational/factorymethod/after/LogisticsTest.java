package com.designpatterns.creational.factorymethod.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogisticsTest {

    @Test
    void subclassesDecideWhichTransportToCreate() {
        assertEquals("Truck delivers books by road", new RoadLogistics().planDelivery("books"));
        assertEquals("Ship delivers books by sea", new SeaLogistics().planDelivery("books"));
    }

    @Test
    void newTransportIsAddedWithoutChangingExistingCode() {
        assertEquals("Plane delivers books by air", new AirLogistics().planDelivery("books"));
    }

    @Test
    void factoryMethodReturnsTheInterfaceType() {
        Transport transport = new SeaLogistics().createTransport();
        assertInstanceOf(Ship.class, transport);
    }
}
