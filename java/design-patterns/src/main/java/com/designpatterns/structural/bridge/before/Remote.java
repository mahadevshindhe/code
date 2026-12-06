package com.designpatterns.structural.bridge.before;

/**
 * BEFORE: remote type and device type are combined through inheritance.
 * <ul>
 *   <li>2 remotes x 2 devices = 4 classes; one more device or remote multiplies the count.</li>
 *   <li>Volume and mute logic is duplicated in every combination.</li>
 * </ul>
 */
public abstract class Remote {

    protected int volume = 10;

    public abstract String volumeUp();

    public int volume() { return volume; }
}

class BasicTvRemote extends Remote {
    @Override
    public String volumeUp() {
        volume = Math.min(100, volume + 10);
        return "TV volume " + volume;
    }
}

class BasicRadioRemote extends Remote {
    @Override
    public String volumeUp() {
        volume = Math.min(100, volume + 10); // duplicated
        return "Radio volume " + volume;
    }
}

class AdvancedTvRemote extends BasicTvRemote {
    String mute() {
        volume = 0;
        return "TV muted";
    }
}

class AdvancedRadioRemote extends BasicRadioRemote {
    String mute() {
        volume = 0; // duplicated
        return "Radio muted";
    }
}
