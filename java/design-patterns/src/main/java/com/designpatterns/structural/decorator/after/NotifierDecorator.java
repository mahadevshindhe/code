package com.designpatterns.structural.decorator.after;

import java.util.ArrayList;
import java.util.List;

/**
 * AFTER: a decorator wraps any {@link Notifier} and adds one channel.
 * Decorators stack at runtime in any combination: one class per channel.
 */
public abstract class NotifierDecorator implements Notifier {

    private final Notifier wrapped;

    protected NotifierDecorator(Notifier wrapped) {
        this.wrapped = wrapped;
    }

    @Override
    public List<String> send(String message) {
        List<String> sent = new ArrayList<>(wrapped.send(message));
        sent.add(channel() + ": " + message);
        return sent;
    }

    protected abstract String channel();
}

class SmsDecorator extends NotifierDecorator {
    SmsDecorator(Notifier wrapped) { super(wrapped); }
    @Override protected String channel() { return "SMS"; }
}

class SlackDecorator extends NotifierDecorator {
    SlackDecorator(Notifier wrapped) { super(wrapped); }
    @Override protected String channel() { return "Slack"; }
}
