package com.designpatterns.structural.decorator.before;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmailNotifierTest {

    @Test
    void eachCombinationNeedsASubclass() {
        assertEquals(List.of("Email: hi", "SMS: hi", "Slack: hi"), new EmailSmsSlackNotifier().send("hi"));
        assertEquals(List.of("Email: hi", "Slack: hi"), new EmailSlackNotifier().send("hi"));
    }
}
