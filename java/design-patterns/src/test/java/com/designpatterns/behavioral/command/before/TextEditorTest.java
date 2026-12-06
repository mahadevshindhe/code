package com.designpatterns.behavioral.command.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextEditorTest {

    @Test
    void actionsModifyTextDirectly() {
        TextEditor editor = new TextEditor();
        editor.onTypeClicked("Hello");
        editor.onDeleteClicked(2);
        assertEquals("Hel", editor.text());
    }

    @Test
    void problem_noUndo() {
        TextEditor editor = new TextEditor();
        editor.onTypeClicked("Hello");
        assertThrows(UnsupportedOperationException.class, editor::onUndoClicked);
    }
}
