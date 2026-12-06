package com.designpatterns.structural.bridge.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RemoteTest {

    @Test
    void eachCombinationIsItsOwnClass() {
        assertEquals("TV volume 20", new BasicTvRemote().volumeUp());
        assertEquals("Radio volume 20", new BasicRadioRemote().volumeUp());
        assertEquals("TV muted", new AdvancedTvRemote().mute());
        assertEquals("Radio muted", new AdvancedRadioRemote().mute());
    }
}
