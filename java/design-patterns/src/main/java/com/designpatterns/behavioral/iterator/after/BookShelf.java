package com.designpatterns.behavioral.iterator.after;

import java.util.Arrays;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * AFTER: traversal is provided by iterators; the storage stays hidden.
 * The array can grow (or be replaced) without affecting any client, and
 * several traversal orders are offered side by side.
 */
public class BookShelf implements Iterable<String> {

    private String[] books = new String[2];
    private int size;

    public void add(String book) {
        if (size == books.length) {
            books = Arrays.copyOf(books, size * 2);
        }
        books[size++] = book;
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private int index;

            @Override public boolean hasNext() { return index < size; }

            @Override public String next() {
                if (!hasNext()) throw new NoSuchElementException();
                return books[index++];
            }
        };
    }

    public Iterator<String> reverseIterator() {
        return new Iterator<>() {
            private int index = size - 1;

            @Override public boolean hasNext() { return index >= 0; }

            @Override public String next() {
                if (!hasNext()) throw new NoSuchElementException();
                return books[index--];
            }
        };
    }
}
