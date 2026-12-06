package com.designpatterns.structural.facade.after;

import com.designpatterns.structural.facade.subsystem.AudioMixer;
import com.designpatterns.structural.facade.subsystem.BitrateReader;
import com.designpatterns.structural.facade.subsystem.CodecFactory;
import com.designpatterns.structural.facade.subsystem.VideoFile;

/**
 * AFTER: the facade offers one simple method and hides the subsystem.
 * Clients depend on {@code VideoConverter} only.
 */
public class VideoConverter {

    private final CodecFactory codecs = new CodecFactory();
    private final BitrateReader reader = new BitrateReader();
    private final AudioMixer mixer = new AudioMixer();

    public String convert(String fileName, String format) {
        VideoFile file = new VideoFile(fileName);
        String buffer = reader.read(file, codecs.extract(file));
        String converted = reader.convert(buffer, codecs.forFormat(format));
        return mixer.fix(converted);
    }
}
