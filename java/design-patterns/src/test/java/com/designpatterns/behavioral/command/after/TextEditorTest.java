package com.designpatterns.behavioral.command.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextEditorTest {

    @Test
    void commandsCanBeUndoneInReverseOrder() {
        Editor editor = new Editor();
        TextEditor ui = new TextEditor();

        ui.run(new TypeCommand(editor, "Hello"));
        ui.run(new TypeCommand(editor, " World"));
        ui.run(new DeleteCommand(editor, 3));
        assertEquals("Hello Wo", editor.text());

        ui.undo();
        assertEquals("Hello World", editor.text());
        ui.undo();
        assertEquals("Hello", editor.text());
        ui.undo();
        assertEquals("", editor.text());
    }

    @Test
    void undoWithEmptyHistoryDoesNothing() {
        Editor editor = new Editor();
        new TextEditor().undo();
        assertEquals("", editor.text());
    }

    @Test
    void deleteMoreThanAvailableIsRestoredExactly() {
        Editor editor = new Editor();
        TextEditor ui = new TextEditor();
        ui.run(new TypeCommand(editor, "ab"));
        ui.run(new DeleteCommand(editor, 10));
        assertEquals("", editor.text());
        ui.undo();
        assertEquals("ab", editor.text());
    }
}
