package com.designpatterns.behavioral.observer.after;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StoreTest {

    @Test
    void subscribersAreNotified() {
        Store store = new Store();
        List<String> emails = new ArrayList<>();
        List<String> audit = new ArrayList<>();
        store.events().subscribe("newProduct", (type, data) -> emails.add("New product: " + data));
        store.events().subscribe("newProduct", (type, data) -> audit.add(type + "=" + data));

        store.addProduct("iPhone");

        assertEquals(List.of("New product: iPhone"), emails);
        assertEquals(List.of("newProduct=iPhone"), audit);
    }

    @Test
    void unsubscribedListenersStopReceiving() {
        Store store = new Store();
        List<String> received = new ArrayList<>();
        EventListener listener = (type, data) -> received.add(data);
        store.events().subscribe("newProduct", listener);

        store.addProduct("A");
        store.events().unsubscribe("newProduct", listener);
        store.addProduct("B");

        assertEquals(List.of("A"), received);
    }

    @Test
    void notifyingWithoutSubscribersIsSafe() {
        assertDoesNotThrow(() -> new Store().addProduct("A"));
    }
}
