package com.designpatterns.behavioral.memento.before;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * BEFORE: history copies the editor's fields one by one. It must change
 * whenever the editor gains a field, and it relies on public setters.
 */
public class History {

    private record State(String text, int cursor) { }

    private final Deque<State> states = new ArrayDeque<>();

    public void backup(Editor editor) {
        states.push(new State(editor.getText(), editor.getCursor()));
    }

    public void undo(Editor editor) {
        if (states.isEmpty()) return;
        State state = states.pop();
        editor.setText(state.text());
        editor.setCursor(state.cursor());
    }
}
