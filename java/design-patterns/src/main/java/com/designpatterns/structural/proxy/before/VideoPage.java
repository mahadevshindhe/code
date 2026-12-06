package com.designpatterns.structural.proxy.before;

/**
 * BEFORE: the page hits the slow service on every request, even for the same
 * video. Adding caching here would mix caching into page logic and repeat it
 * in every client of the service.
 */
public class VideoPage {

    private final YouTubeService service;

    public VideoPage(YouTubeService service) {
        this.service = service;
    }

    public String render(String id) {
        return "<video>" + service.downloadVideo(id) + "</video>";
    }
}
