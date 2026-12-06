package com.designpatterns.structural.bridge.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RemoteControlTest {

    @Test
    void anyRemoteWorksWithAnyDevice() {
        assertEquals("TV volume 20", new RemoteControl(new Tv()).volumeUp());
        assertEquals("Radio volume 20", new RemoteControl(new Radio()).volumeUp());
        assertEquals("TV muted", new AdvancedRemoteControl(new Tv()).mute());
        assertEquals("Radio muted", new AdvancedRemoteControl(new Radio()).mute());
    }

    @Test
    void volumeIsCappedAt100() {
        Device tv = new Tv();
        RemoteControl remote = new RemoteControl(tv);
        for (int i = 0; i < 20; i++) remote.volumeUp();
        assertEquals(100, tv.volume());
    }
}
