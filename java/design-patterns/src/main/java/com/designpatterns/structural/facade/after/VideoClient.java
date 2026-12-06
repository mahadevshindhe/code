package com.designpatterns.structural.facade.after;

/** The client now needs one line and one dependency. */
public class VideoClient {

    private final VideoConverter converter = new VideoConverter();

    public String convertForUpload(String fileName, String format) {
        return converter.convert(fileName, format);
    }
}
