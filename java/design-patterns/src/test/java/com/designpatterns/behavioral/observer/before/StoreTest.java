package com.designpatterns.behavioral.observer.before;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StoreTest {

    @Test
    void storeCallsEachDependentDirectly() {
        Store store = new Store();
        store.addProduct("iPhone");
        assertEquals(List.of("New product: iPhone"), store.email().sent);
        assertEquals(List.of("New product: iPhone"), store.audit().entries);
    }
}
