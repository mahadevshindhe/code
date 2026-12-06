package com.designpatterns.structural.proxy.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CachedVideoServiceTest {

    @Test
    void proxyCachesRepeatedRequests() {
        YouTubeService real = new YouTubeService();
        VideoPage page = new VideoPage(new CachedVideoService(real));
        assertEquals("<video>video-42</video>", page.render("42"));
        assertEquals("<video>video-42</video>", page.render("42"));
        assertEquals(1, real.calls());
    }

    @Test
    void differentVideosStillReachTheRealService() {
        YouTubeService real = new YouTubeService();
        VideoService proxy = new CachedVideoService(real);
        proxy.downloadVideo("1");
        proxy.downloadVideo("2");
        assertEquals(2, real.calls());
    }
}
