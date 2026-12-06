package com.designpatterns.behavioral.memento.after;

/**
 * AFTER: the originator produces and restores its own snapshots.
 * No setters: state changes only through editor operations.
 */
public class Editor {

    private String text = "";
    private int cursor;

    public void type(String input) {
        text = text + input;
        cursor = text.length();
    }

    public String text() { return text; }

    public int cursor() { return cursor; }

    public Snapshot save() {
        return new Snapshot(text, cursor);
    }

    public void restore(Snapshot snapshot) {
        this.text = snapshot.text;
        this.cursor = snapshot.cursor;
    }

    /** The memento: opaque to everyone except {@link Editor}. */
    public static final class Snapshot {
        private final String text;
        private final int cursor;

        private Snapshot(String text, int cursor) {
            this.text = text;
            this.cursor = cursor;
        }
    }
}
