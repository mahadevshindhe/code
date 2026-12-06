package com.designpatterns.structural.bridge.after;

/**
 * AFTER: the abstraction (remote) holds a reference to the implementation (device).
 * Remotes and devices now vary independently: N remotes + M devices = N + M classes.
 */
public class RemoteControl {

    protected final Device device;

    public RemoteControl(Device device) {
        this.device = device;
    }

    public String volumeUp() {
        device.setVolume(Math.min(100, device.volume() + 10));
        return device.name() + " volume " + device.volume();
    }
}

class AdvancedRemoteControl extends RemoteControl {

    AdvancedRemoteControl(Device device) {
        super(device);
    }

    String mute() {
        device.setVolume(0);
        return device.name() + " muted";
    }
}
