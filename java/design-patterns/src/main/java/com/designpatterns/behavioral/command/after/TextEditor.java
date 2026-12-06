package com.designpatterns.behavioral.command.after;

import java.util.ArrayDeque;
import java.util.Deque;

/** The invoker: runs commands and keeps their history for undo. */
public class TextEditor {

    private final Deque<Command> history = new ArrayDeque<>();

    public void run(Command command) {
        command.execute();
        history.push(command);
    }

    public void undo() {
        if (!history.isEmpty()) {
            history.pop().undo();
        }
    }
}
