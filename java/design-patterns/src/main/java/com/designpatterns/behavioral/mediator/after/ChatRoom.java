package com.designpatterns.behavioral.mediator.after;

import java.util.ArrayList;
import java.util.List;

/**
 * AFTER: the mediator. Users talk only to the room; the room decides who
 * receives what. Users no longer know about each other.
 */
public class ChatRoom {

    private final List<User> members = new ArrayList<>();

    public User join(String name) {
        User user = new User(name, this);
        members.add(user);
        return user;
    }

    void broadcast(User from, String message) {
        for (User member : members) {
            if (member != from) {
                member.receive(from.name() + ": " + message);
            }
        }
    }
}
