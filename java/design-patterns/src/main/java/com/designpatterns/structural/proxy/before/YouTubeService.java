package com.designpatterns.structural.proxy.before;

/** A slow remote service (simulated). Counts how often it is really called. */
public class YouTubeService {

    private int calls;

    public String downloadVideo(String id) {
        calls++; // imagine a slow network round-trip here
        return "video-" + id;
    }

    public int calls() {
        return calls;
    }
}
