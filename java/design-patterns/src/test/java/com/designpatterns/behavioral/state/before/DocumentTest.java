package com.designpatterns.behavioral.state.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DocumentTest {

    @Test
    void stateStringDrivesBehaviour() {
        Document doc = new Document(true);
        doc.publish();
        assertEquals("moderation", doc.state());
        doc.publish();
        assertEquals("published", doc.state());
    }
}
