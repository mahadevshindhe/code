package com.designpatterns.structural.facade.subsystem;

/** Part of a complex third-party video library. */
public class BitrateReader {

    public String read(VideoFile file, String codec) {
        return "buffer(" + file.name() + ":" + codec + ")";
    }

    public String convert(String buffer, String targetCodec) {
        return buffer + "->" + targetCodec;
    }
}
