package com.examples.concurrency.lab04;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Lab 04: Treiber's lock-free stack. Every operation is one CAS on the head pointer.
 * Nodes are immutable and never reused, so the ABA problem cannot occur (the GC helps here).
 */
public final class TreiberStack<T> {

    private record Node<T>(T item, Node<T> next) {
    }

    private final AtomicReference<Node<T>> head = new AtomicReference<>();

    public void push(T item) {
        Node<T> oldHead;
        Node<T> newHead;
        do {
            oldHead = head.get();
            newHead = new Node<>(item, oldHead);
        } while (!head.compareAndSet(oldHead, newHead));
    }

    /** Returns null when empty. */
    public T pop() {
        Node<T> oldHead;
        do {
            oldHead = head.get();
            if (oldHead == null) {
                return null;
            }
        } while (!head.compareAndSet(oldHead, oldHead.next()));
        return oldHead.item();
    }

    public boolean isEmpty() {
        return head.get() == null;
    }
}
