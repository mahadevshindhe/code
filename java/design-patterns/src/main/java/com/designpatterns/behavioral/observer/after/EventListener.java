package com.designpatterns.behavioral.observer.after;

/** The subscriber interface. */
@FunctionalInterface
public interface EventListener {
    void update(String eventType, String data);
}
