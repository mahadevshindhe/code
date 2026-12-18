package com.example.tikalabs.lab08;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.apache.tika.config.loader.TikaJsonConfig;
import org.apache.tika.exception.TikaException;
import org.apache.tika.pipes.api.FetchEmitTuple;
import org.apache.tika.pipes.api.PipesResult;
import org.apache.tika.pipes.api.emitter.EmitKey;
import org.apache.tika.pipes.api.fetcher.FetchKey;
import org.apache.tika.pipes.core.PipesConfig;
import org.apache.tika.pipes.core.PipesException;
import org.apache.tika.pipes.core.PipesParser;

import com.example.tikalabs.common.PipesConfigs;

/**
 * Fetch, parse, emit. This process only passes keys around: the forked worker reads each file
 * through the fetcher, parses it, and writes the JSON through the emitter.
 */
final class PipesIngest {

    private PipesIngest() {
    }

    static Map<String, PipesResult> run(Path input, Path output)
            throws IOException, TikaException, PipesException, InterruptedException {
        TikaJsonConfig config = PipesConfigs.fileSystem(input, output, 60_000, 30_000);
        List<String> names;
        try (Stream<Path> files = Files.list(input)) {
            names = files.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).sorted().toList();
        }

        Map<String, PipesResult> results = new TreeMap<>();
        try (PipesParser pipes = PipesParser.load(config, PipesConfig.load(config))) {
            // shortcut: one document at a time, use AsyncProcessor or tika-async-cli for bulk loads
            for (String name : names) {
                results.put(name, pipes.parse(new FetchEmitTuple(name,
                        new FetchKey(PipesConfigs.FETCHER, name),
                        new EmitKey(PipesConfigs.EMITTER, name))));
            }
        }
        return results;
    }
}
