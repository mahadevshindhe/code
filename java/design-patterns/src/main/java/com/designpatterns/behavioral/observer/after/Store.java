package com.designpatterns.behavioral.observer.after;

/**
 * AFTER: the publisher. It announces events and does not know who listens;
 * subscribers come and go at runtime without changing this class.
 */
public class Store {

    private final EventManager events = new EventManager();

    public EventManager events() {
        return events;
    }

    public void addProduct(String product) {
        events.notify("newProduct", product);
    }
}
