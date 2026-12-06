package com.designpatterns.behavioral.mediator.before;

import java.util.ArrayList;
import java.util.List;

/**
 * BEFORE: every user keeps direct references to the other users.
 * <ul>
 *   <li>Each newcomer must be wired to every existing member by hand (n² links).</li>
 *   <li>Forgetting one link silently drops messages.</li>
 * </ul>
 */
public class User {

    private final String name;
    private final List<User> contacts = new ArrayList<>();
    private final List<String> inbox = new ArrayList<>();

    public User(String name) {
        this.name = name;
    }

    public void addContact(User other) {
        contacts.add(other);
    }

    public void send(String message) {
        for (User contact : contacts) {
            contact.inbox.add(name + ": " + message);
        }
    }

    public List<String> inbox() {
        return List.copyOf(inbox);
    }
}
