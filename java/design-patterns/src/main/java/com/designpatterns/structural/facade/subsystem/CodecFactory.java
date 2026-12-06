package com.designpatterns.structural.facade.subsystem;

/** Part of a complex third-party video library. */
public class CodecFactory {

    public String extract(VideoFile file) {
        return forFormat(file.extension());
    }

    public String forFormat(String format) {
        return switch (format) {
            case "mp4" -> "MPEG4";
            case "ogg" -> "OGG";
            default -> throw new IllegalArgumentException("Unsupported format: " + format);
        };
    }
}
