package com.designpatterns.behavioral.iterator.before;

/**
 * BEFORE: the shelf hands out its internal array.
 * <ul>
 *   <li>Clients write index loops tied to the storage; switching to a list or a database breaks them.</li>
 *   <li>Clients see empty slots and can modify the shelf behind its back.</li>
 * </ul>
 */
public class BookShelf {

    private final String[] books = new String[10];
    private int size;

    public void add(String book) {
        books[size++] = book;
    }

    public String[] getBooks() {
        return books;
    }

    public int size() {
        return size;
    }
}
