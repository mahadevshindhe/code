package com.designpatterns.structural.proxy.after;

/** Shared interface of the real service and its proxy. */
public interface VideoService {
    String downloadVideo(String id);
}
