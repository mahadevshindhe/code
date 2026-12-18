package com.example.tikalabs.common;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.apache.tika.config.loader.TikaJsonConfig;
import org.apache.tika.exception.TikaConfigException;

/** Builds the JSON configuration for a one-worker, file-system-to-file-system pipeline. */
public final class PipesConfigs {

    public static final String FETCHER = "fsf";
    public static final String EMITTER = "fse";

    private static final ObjectMapper JSON = new ObjectMapper();

    private PipesConfigs() {
    }

    public static TikaJsonConfig fileSystem(Path input, Path output, long totalMillis, long progressMillis)
            throws IOException, TikaConfigException {
        ObjectNode root = JSON.createObjectNode();

        root.putObject("fetchers").putObject(FETCHER).putObject("file-system-fetcher")
                .put("basePath", input.toAbsolutePath().toString());
        root.putObject("emitters").putObject(EMITTER).putObject("file-system-emitter")
                .put("basePath", output.toAbsolutePath().toString())
                .put("fileExtension", "json")
                .put("onExists", "REPLACE");

        ObjectNode pipes = root.putObject("pipes");
        pipes.put("numClients", 1);
        // The default, DYNAMIC, hands small results back to the caller to emit (PARSE_SUCCESS).
        // EMIT_ALL makes the fork write everything itself (EMIT_SUCCESS).
        pipes.putObject("emitStrategy").put("type", "EMIT_ALL");
        // Production installs put plugin zips in plugin-roots. The labs already have the
        // file-system plugin on the classpath, so the fork is told to look there instead.
        pipes.putArray("forkedJvmArgs").add("-Xmx512m").add("-Dtika.plugins.classpath=true");
        root.put("plugin-roots", Files.createDirectories(output.resolve("no-plugin-zips"))
                .toAbsolutePath().toString());

        root.putObject("parse-context").putObject("timeout-limits")
                .put("totalTaskTimeoutMillis", totalMillis)
                .put("progressTimeoutMillis", progressMillis);

        return TikaJsonConfig.load(new ByteArrayInputStream(JSON.writeValueAsBytes(root)));
    }
}
