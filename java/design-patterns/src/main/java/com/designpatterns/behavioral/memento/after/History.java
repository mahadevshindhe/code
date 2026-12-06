package com.designpatterns.behavioral.memento.after;

import java.util.ArrayDeque;
import java.util.Deque;

/** The caretaker: stores snapshots without looking inside them. */
public class History {

    private final Deque<Editor.Snapshot> snapshots = new ArrayDeque<>();

    public void backup(Editor editor) {
        snapshots.push(editor.save());
    }

    public void undo(Editor editor) {
        if (!snapshots.isEmpty()) {
            editor.restore(snapshots.pop());
        }
    }
}
