package com.designpatterns.structural.proxy.after;

/** The real subject: slow remote service (simulated). */
public class YouTubeService implements VideoService {

    private int calls;

    @Override
    public String downloadVideo(String id) {
        calls++;
        return "video-" + id;
    }

    public int calls() {
        return calls;
    }
}
