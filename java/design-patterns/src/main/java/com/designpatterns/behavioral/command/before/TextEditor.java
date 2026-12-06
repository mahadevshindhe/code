package com.designpatterns.behavioral.command.before;

/**
 * BEFORE: UI actions call the text buffer directly. Nothing records what
 * happened, so undo is impossible, and the same action triggered from a
 * button, a shortcut and a menu is duplicated in each.
 */
public class TextEditor {

    private final StringBuilder text = new StringBuilder();

    public void onTypeClicked(String input) {
        text.append(input);
    }

    public void onDeleteClicked(int count) {
        text.setLength(Math.max(0, text.length() - count));
    }

    public void onUndoClicked() {
        throw new UnsupportedOperationException("No history of actions: cannot undo");
    }

    public String text() {
        return text.toString();
    }
}
