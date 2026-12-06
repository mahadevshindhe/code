package com.designpatterns.structural.facade.subsystem;

/** Part of a complex third-party video library. */
public class AudioMixer {
    public String fix(String data) {
        return data + "+audio";
    }
}
