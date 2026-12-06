package com.designpatterns.creational.factorymethod.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogisticsServiceTest {

    private final LogisticsService service = new LogisticsService();

    @Test
    void createsTransportsThroughConditionals() {
        assertEquals("Truck delivers books by road", service.planDelivery("road", "books"));
        assertEquals("Ship delivers books by sea", service.planDelivery("sea", "books"));
    }

    @Test
    void problem_newTransportRequiresEditingTheService() {
        assertThrows(IllegalArgumentException.class, () -> service.planDelivery("air", "books"));
    }
}
