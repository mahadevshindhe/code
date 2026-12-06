package com.designpatterns.structural.proxy.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VideoPageTest {

    @Test
    void problem_sameVideoIsDownloadedEveryTime() {
        YouTubeService service = new YouTubeService();
        VideoPage page = new VideoPage(service);
        page.render("42");
        page.render("42");
        assertEquals(2, service.calls());
    }
}
