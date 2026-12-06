package com.designpatterns.structural.decorator.after;

import java.util.ArrayList;
import java.util.List;

/** The component interface shared by the base notifier and all decorators. */
public interface Notifier {
    List<String> send(String message);
}

/** The concrete component. */
class EmailNotifier implements Notifier {
    @Override
    public List<String> send(String message) {
        List<String> sent = new ArrayList<>();
        sent.add("Email: " + message);
        return sent;
    }
}
