package com.examples.codesmells.ooabusers.refusedbequest.after;

import java.util.ArrayList;
import java.util.List;

/**
 * Fix: Replace Inheritance with Delegation. Stack now holds a list instead of being one, and
 * exposes only push, pop, peek, size and isEmpty, so callers can no longer break its rules.
 */
public class Stack<T> {
    private final List<T> items = new ArrayList<>();

    public void push(T item) {
        items.add(item);
    }

    public T pop() {
        if (items.isEmpty()) {
            throw new IllegalStateException("empty stack");
        }
        return items.removeLast();
    }

    public T peek() {
        if (items.isEmpty()) {
            throw new IllegalStateException("empty stack");
        }
        return items.getLast();
    }

    public int size() {
        return items.size();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }
}
