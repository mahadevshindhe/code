package com.designpatterns.behavioral.mediator.after;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatRoomTest {

    @Test
    void roomDeliversToEveryOtherMember() {
        ChatRoom room = new ChatRoom();
        User alice = room.join("alice");
        User bob = room.join("bob");
        User carol = room.join("carol");

        alice.send("hi");

        assertEquals(List.of("alice: hi"), bob.inbox());
        assertEquals(List.of("alice: hi"), carol.inbox());
        assertTrue(alice.inbox().isEmpty());
    }
}
