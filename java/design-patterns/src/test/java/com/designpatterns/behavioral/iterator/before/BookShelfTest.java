package com.designpatterns.behavioral.iterator.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BookShelfTest {

    @Test
    void problem_clientsSeeTheInternalStorage() {
        BookShelf shelf = new BookShelf();
        shelf.add("Dune");
        shelf.add("Emma");

        String[] books = shelf.getBooks();
        assertEquals(10, books.length); // empty slots leak out
        assertNull(books[2]);

        books[0] = "Hacked"; // and the shelf can be changed behind its back
        assertEquals("Hacked", shelf.getBooks()[0]);
    }
}
