package com.designpatterns.behavioral.iterator.after;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class BookShelfTest {

    private BookShelf shelf(String... titles) {
        BookShelf shelf = new BookShelf();
        for (String t : titles) shelf.add(t);
        return shelf;
    }

    @Test
    void forEachWorksWithoutKnowingTheStorage() {
        List<String> seen = new ArrayList<>();
        for (String book : shelf("Dune", "Emma", "Ulysses")) { // grows past initial capacity
            seen.add(book);
        }
        assertEquals(List.of("Dune", "Emma", "Ulysses"), seen);
    }

    @Test
    void alternativeTraversalOrder() {
        List<String> seen = new ArrayList<>();
        shelf("Dune", "Emma", "Ulysses").reverseIterator().forEachRemaining(seen::add);
        assertEquals(List.of("Ulysses", "Emma", "Dune"), seen);
    }

    @Test
    void exhaustedIteratorThrows() {
        Iterator<String> it = shelf().iterator();
        assertFalse(it.hasNext());
        assertThrows(NoSuchElementException.class, it::next);
    }
}
