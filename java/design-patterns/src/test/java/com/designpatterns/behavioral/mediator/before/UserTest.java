package com.designpatterns.behavioral.mediator.before;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    @Test
    void problem_everyLinkMustBeWiredByHand() {
        User alice = new User("alice");
        User bob = new User("bob");
        User carol = new User("carol");
        alice.addContact(bob); // forgot alice -> carol

        alice.send("hi");

        assertEquals(List.of("alice: hi"), bob.inbox());
        assertTrue(carol.inbox().isEmpty()); // message silently lost
    }
}
