package com.designpatterns.structural.proxy.after;

import java.util.HashMap;
import java.util.Map;

/**
 * AFTER: a caching proxy with the same interface as the real service.
 * Clients don't change; repeated requests never reach the slow service.
 */
public class CachedVideoService implements VideoService {

    private final VideoService real;
    private final Map<String, String> cache = new HashMap<>();

    public CachedVideoService(VideoService real) {
        this.real = real;
    }

    @Override
    public String downloadVideo(String id) {
        return cache.computeIfAbsent(id, real::downloadVideo);
    }
}
