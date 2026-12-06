package com.designpatterns.structural.facade.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VideoClientTest {

    @Test
    void clientOrchestratesTheWholeSubsystem() {
        assertEquals("buffer(cat.ogg:OGG)->MPEG4+audio", new VideoClient().convertForUpload("cat.ogg", "mp4"));
    }
}
