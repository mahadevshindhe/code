package com.examples.codesmells.ooabusers.refusedbequest.before;

import java.util.ArrayList;

/**
 * Smell: Refused Bequest — Stack extends ArrayList to reuse its storage, but it wants only a few of
 * the methods it inherits. Callers can still call add(0, x), remove(3) or set(1, y), all of which
 * break the last-in-first-out rule. Stack is not really an ArrayList.
 */
public class Stack<T> extends ArrayList<T> {

    public void push(T item) {
        add(item);
    }

    public T pop() {
        if (isEmpty()) {
            throw new IllegalStateException("empty stack");
        }
        return remove(size() - 1);
    }

    public T peek() {
        if (isEmpty()) {
            throw new IllegalStateException("empty stack");
        }
        return get(size() - 1);
    }
}
