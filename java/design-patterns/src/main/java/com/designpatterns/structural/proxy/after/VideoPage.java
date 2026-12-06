package com.designpatterns.structural.proxy.after;

/** Unchanged page logic, now depending on the interface. */
public class VideoPage {

    private final VideoService service;

    public VideoPage(VideoService service) {
        this.service = service;
    }

    public String render(String id) {
        return "<video>" + service.downloadVideo(id) + "</video>";
    }
}
