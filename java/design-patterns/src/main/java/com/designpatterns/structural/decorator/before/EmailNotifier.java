package com.designpatterns.structural.decorator.before;

import java.util.ArrayList;
import java.util.List;

/**
 * BEFORE: one subclass per combination of channels.
 * <ul>
 *   <li>Email+SMS, Email+Slack, Email+SMS+Slack... the class count grows exponentially.</li>
 *   <li>Combinations are fixed at compile time; users cannot pick channels at runtime.</li>
 * </ul>
 */
public class EmailNotifier {
    public List<String> send(String message) {
        List<String> sent = new ArrayList<>();
        sent.add("Email: " + message);
        return sent;
    }
}

class EmailSmsNotifier extends EmailNotifier {
    @Override
    public List<String> send(String message) {
        List<String> sent = super.send(message);
        sent.add("SMS: " + message);
        return sent;
    }
}

class EmailSlackNotifier extends EmailNotifier {
    @Override
    public List<String> send(String message) {
        List<String> sent = super.send(message);
        sent.add("Slack: " + message);
        return sent;
    }
}

class EmailSmsSlackNotifier extends EmailSmsNotifier {
    @Override
    public List<String> send(String message) {
        List<String> sent = super.send(message);
        sent.add("Slack: " + message); // duplicated from EmailSlackNotifier
        return sent;
    }
}
