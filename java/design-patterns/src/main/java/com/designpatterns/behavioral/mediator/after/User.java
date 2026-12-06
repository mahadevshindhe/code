package com.designpatterns.behavioral.mediator.after;

import java.util.ArrayList;
import java.util.List;

/** A colleague: depends only on the mediator. */
public class User {

    private final String name;
    private final ChatRoom room;
    private final List<String> inbox = new ArrayList<>();

    User(String name, ChatRoom room) {
        this.name = name;
        this.room = room;
    }

    public String name() {
        return name;
    }

    public void send(String message) {
        room.broadcast(this, message);
    }

    void receive(String message) {
        inbox.add(message);
    }

    public List<String> inbox() {
        return List.copyOf(inbox);
    }
}
