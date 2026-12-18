package com.example.tikalabs.common;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Tika starts forked JVMs with this JVM's java.class.path. Under mvn exec:java that property
 * describes Maven itself, so the real classpath has to be copied in from the plugin's class loader.
 */
public final class ForkClasspath {

    private ForkClasspath() {
    }

    /** Does nothing when the program was started normally, from an IDE or with java -cp. */
    public static void fixForExecJava() throws URISyntaxException {
        if (ForkClasspath.class.getClassLoader() instanceof URLClassLoader loader) {
            List<String> entries = new ArrayList<>();
            for (URL url : loader.getURLs()) {
                entries.add(Path.of(url.toURI()).toString());
            }
            System.setProperty("java.class.path", String.join(File.pathSeparator, entries));
        }
    }
}
