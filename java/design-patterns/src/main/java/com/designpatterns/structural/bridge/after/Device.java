package com.designpatterns.structural.bridge.after;

/** The implementation side of the bridge. */
public interface Device {
    String name();
    int volume();
    void setVolume(int volume);
}

class Tv implements Device {
    private int volume = 10;
    @Override public String name() { return "TV"; }
    @Override public int volume() { return volume; }
    @Override public void setVolume(int volume) { this.volume = volume; }
}

class Radio implements Device {
    private int volume = 10;
    @Override public String name() { return "Radio"; }
    @Override public int volume() { return volume; }
    @Override public void setVolume(int volume) { this.volume = volume; }
}
