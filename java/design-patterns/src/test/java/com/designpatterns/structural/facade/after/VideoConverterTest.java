package com.designpatterns.structural.facade.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VideoConverterTest {

    @Test
    void facadeGivesTheSameResultThroughOneCall() {
        assertEquals("buffer(cat.ogg:OGG)->MPEG4+audio", new VideoConverter().convert("cat.ogg", "mp4"));
    }

    @Test
    void clientDependsOnlyOnTheFacade() {
        assertEquals("buffer(dog.mp4:MPEG4)->OGG+audio", new VideoClient().convertForUpload("dog.mp4", "ogg"));
    }

    @Test
    void subsystemErrorsStillSurface() {
        assertThrows(IllegalArgumentException.class, () -> new VideoConverter().convert("cat.avi", "mp4"));
    }
}
