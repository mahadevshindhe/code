package com.designpatterns.behavioral.state.after;

/**
 * AFTER: each state is a class that owns its own transitions.
 * Methods return the next state, so a new state is a new class.
 */
public interface DocumentState {
    DocumentState publish(Document document);
    DocumentState reject();
    String label();
}

class Draft implements DocumentState {
    @Override public DocumentState publish(Document document) { return new Moderation(); }
    @Override public DocumentState reject() { return this; }
    @Override public String label() { return "draft"; }
}

class Moderation implements DocumentState {
    @Override public DocumentState publish(Document document) {
        return document.userIsAdmin() ? new Published() : this;
    }
    @Override public DocumentState reject() { return new Draft(); }
    @Override public String label() { return "moderation"; }
}

class Published implements DocumentState {
    @Override public DocumentState publish(Document document) { return this; }
    @Override public DocumentState reject() { return this; }
    @Override public String label() { return "published"; }
}
