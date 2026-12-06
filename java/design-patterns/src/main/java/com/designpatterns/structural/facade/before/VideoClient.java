package com.designpatterns.structural.facade.before;

import com.designpatterns.structural.facade.subsystem.AudioMixer;
import com.designpatterns.structural.facade.subsystem.BitrateReader;
import com.designpatterns.structural.facade.subsystem.CodecFactory;
import com.designpatterns.structural.facade.subsystem.VideoFile;

/**
 * BEFORE: the client must know four subsystem classes and call them in the
 * right order. Every client repeats this, and a library change breaks all of them.
 */
public class VideoClient {

    public String convertForUpload(String fileName, String format) {
        VideoFile file = new VideoFile(fileName);
        CodecFactory codecs = new CodecFactory();
        String sourceCodec = codecs.extract(file);
        String targetCodec = codecs.forFormat(format);
        BitrateReader reader = new BitrateReader();
        String buffer = reader.read(file, sourceCodec);
        String converted = reader.convert(buffer, targetCodec);
        return new AudioMixer().fix(converted);
    }
}
