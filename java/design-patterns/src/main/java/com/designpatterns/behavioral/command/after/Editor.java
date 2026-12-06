package com.designpatterns.behavioral.command.after;

/** The receiver: does the real work, knows nothing about commands. */
public class Editor {

    private final StringBuilder text = new StringBuilder();

    public void insert(String input) {
        text.append(input);
    }

    /** Removes up to {@code count} trailing characters and returns them. */
    public String deleteLast(int count) {
        int start = Math.max(0, text.length() - count);
        String removed = text.substring(start);
        text.setLength(start);
        return removed;
    }

    public String text() {
        return text.toString();
    }
}
