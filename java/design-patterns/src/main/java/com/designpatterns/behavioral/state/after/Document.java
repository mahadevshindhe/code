package com.designpatterns.behavioral.state.after;

/** The context: delegates behaviour to its current state object. */
public class Document {

    private final boolean userIsAdmin;
    private DocumentState state = new Draft();

    public Document(boolean userIsAdmin) {
        this.userIsAdmin = userIsAdmin;
    }

    public void publish() {
        state = state.publish(this);
    }

    public void reject() {
        state = state.reject();
    }

    public String state() {
        return state.label();
    }

    boolean userIsAdmin() {
        return userIsAdmin;
    }
}
