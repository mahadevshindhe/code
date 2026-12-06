package com.designpatterns.behavioral.memento.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EditorTest {

    @Test
    void snapshotsRestorePreviousStates() {
        Editor editor = new Editor();
        History history = new History();

        editor.type("Hello");
        history.backup(editor);
        editor.type(" World");
        history.backup(editor);
        editor.type("!!!");

        history.undo(editor);
        assertEquals("Hello World", editor.text());
        assertEquals(11, editor.cursor());

        history.undo(editor);
        assertEquals("Hello", editor.text());
        assertEquals(5, editor.cursor());
    }

    @Test
    void undoWithoutSnapshotsKeepsState() {
        Editor editor = new Editor();
        editor.type("x");
        new History().undo(editor);
        assertEquals("x", editor.text());
    }
}
