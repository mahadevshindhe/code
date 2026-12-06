package com.designpatterns.behavioral.state.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DocumentTest {

    @Test
    void adminPublishesThroughModeration() {
        Document doc = new Document(true);
        assertEquals("draft", doc.state());
        doc.publish();
        assertEquals("moderation", doc.state());
        doc.publish();
        assertEquals("published", doc.state());
    }

    @Test
    void nonAdminStaysInModeration() {
        Document doc = new Document(false);
        doc.publish();
        doc.publish();
        assertEquals("moderation", doc.state());
    }

    @Test
    void rejectSendsModerationBackToDraft() {
        Document doc = new Document(false);
        doc.publish();
        doc.reject();
        assertEquals("draft", doc.state());
    }

    @Test
    void publishedIsFinal() {
        Document doc = new Document(true);
        doc.publish();
        doc.publish();
        doc.reject();
        assertEquals("published", doc.state());
    }
}
