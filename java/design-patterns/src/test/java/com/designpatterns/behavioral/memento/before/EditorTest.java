package com.designpatterns.behavioral.memento.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EditorTest {

    @Test
    void undoWorksThroughPublicSetters() {
        Editor editor = new Editor();
        History history = new History();
        editor.type("Hello");
        history.backup(editor);
        editor.type(" World");
        history.undo(editor);
        assertEquals("Hello", editor.getText());
    }

    @Test
    void problem_anyoneCanCorruptTheState() {
        Editor editor = new Editor();
        editor.type("Hi");
        editor.setCursor(999); // cursor far beyond the text
        assertEquals(999, editor.getCursor());
    }
}
