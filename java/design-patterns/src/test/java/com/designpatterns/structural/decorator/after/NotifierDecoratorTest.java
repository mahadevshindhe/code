package com.designpatterns.structural.decorator.after;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NotifierDecoratorTest {

    @Test
    void decoratorsStackAtRuntime() {
        Notifier notifier = new SlackDecorator(new SmsDecorator(new EmailNotifier()));
        assertEquals(List.of("Email: hi", "SMS: hi", "Slack: hi"), notifier.send("hi"));
    }

    @Test
    void anyCombinationWithoutNewClasses() {
        assertEquals(List.of("Email: hi", "Slack: hi"), new SlackDecorator(new EmailNotifier()).send("hi"));
        assertEquals(List.of("Email: hi"), new EmailNotifier().send("hi"));
    }

    @Test
    void sameDecoratorCanBeAppliedTwice() {
        Notifier notifier = new SmsDecorator(new SmsDecorator(new EmailNotifier()));
        assertEquals(3, notifier.send("x").size());
    }
}
