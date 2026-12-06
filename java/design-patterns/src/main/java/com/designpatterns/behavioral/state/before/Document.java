package com.designpatterns.behavioral.state.before;

/**
 * BEFORE: behaviour depends on a state string checked in every method.
 * <ul>
 *   <li>A new state (e.g. "archived") means editing every switch.</li>
 *   <li>Transition rules are scattered and easy to get inconsistent.</li>
 * </ul>
 */
public class Document {

    private final boolean userIsAdmin;
    private String state = "draft";

    public Document(boolean userIsAdmin) {
        this.userIsAdmin = userIsAdmin;
    }

    public void publish() {
        switch (state) {
            case "draft" -> state = "moderation";
            case "moderation" -> {
                if (userIsAdmin) state = "published";
            }
            case "published" -> { /* nothing to do */ }
            default -> throw new IllegalStateException("Unknown state: " + state);
        }
    }

    public void reject() {
        switch (state) {
            case "moderation" -> state = "draft";
            case "draft", "published" -> { /* nothing to do */ }
            default -> throw new IllegalStateException("Unknown state: " + state);
        }
    }

    public String state() {
        return state;
    }
}
