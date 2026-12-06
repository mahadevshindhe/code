package com.designpatterns.behavioral.command.after;

/**
 * AFTER: each action is an object that knows how to do and undo itself.
 * Commands can be stored, queued, logged and replayed.
 */
public interface Command {
    void execute();
    void undo();
}

class TypeCommand implements Command {
    private final Editor editor;
    private final String input;

    TypeCommand(Editor editor, String input) {
        this.editor = editor;
        this.input = input;
    }

    @Override public void execute() { editor.insert(input); }
    @Override public void undo() { editor.deleteLast(input.length()); }
}

class DeleteCommand implements Command {
    private final Editor editor;
    private final int count;
    private String removed = "";

    DeleteCommand(Editor editor, int count) {
        this.editor = editor;
        this.count = count;
    }

    @Override public void execute() { removed = editor.deleteLast(count); }
    @Override public void undo() { editor.insert(removed); }
}
