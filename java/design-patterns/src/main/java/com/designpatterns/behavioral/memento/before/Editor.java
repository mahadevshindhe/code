package com.designpatterns.behavioral.memento.before;

/**
 * BEFORE: to support undo from outside, the editor exposes setters for all
 * its state. Anyone can now put it in an invalid state (cursor past the end).
 */
public class Editor {

    private String text = "";
    private int cursor;

    public void type(String input) {
        text = text + input;
        cursor = text.length();
    }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public int getCursor() { return cursor; }
    public void setCursor(int cursor) { this.cursor = cursor; }
}
