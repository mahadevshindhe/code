package com.example.docling;

import ai.docling.serve.api.convert.request.ConvertDocumentRequest;
import ai.docling.serve.api.convert.request.options.ConvertDocumentOptions;
import ai.docling.serve.api.convert.request.options.OutputFormat;
import ai.docling.serve.api.convert.request.options.ProcessingPipeline;
import ai.docling.serve.api.convert.request.source.FileSource;
import ai.docling.serve.api.convert.request.target.InBodyTarget;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import tools.jackson.databind.json.JsonMapper;

/** {@code mvn -q compile exec:java -Dexec.args="a.pdf b.docx"} */
public final class Main {

    static final ConvertDocumentOptions OPTIONS =
            ConvertDocumentOptions.builder()
                    .toFormat(OutputFormat.JSON)
                    .toFormat(OutputFormat.MARKDOWN)
                    .pipeline(ProcessingPipeline.STANDARD)
                    .doOcr(true)
                    .doTableStructure(true)
                    .includeImages(false)
                    .documentTimeout(Duration.ofMinutes(10))
                    .build();

    private Main() {}

    public static void main(String[] args) throws InterruptedException {
        var env = System.getenv();
        // Two in flight: one converts and one waits, so the single worker in compose.yaml is never idle.
        var gateway =
                new DoclingGateway(
                        URI.create(env.getOrDefault("DOCLING_URL", "http://localhost:5001")),
                        env.get("DOCLING_API_KEY"),
                        new ConcurrentHashMap<>(),
                        2,
                        Duration.ofSeconds(1));
        String optionsJson = JsonMapper.builder().build().writeValueAsString(OPTIONS);
        String serverVersion = env.getOrDefault("DOCLING_VERSION", "v1.43.0");

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var jobs =
                    Stream.of(args)
                            .map(Path::of)
                            .map(file -> (Callable<String>) () -> {
                                var key = ConversionKey.of(file, optionsJson, serverVersion);
                                var outcome =
                                        gateway.convert(key, request(file), Path.of("."), Duration.ofMinutes(15), 3);
                                return file + " -> " + describe(outcome);
                            })
                            .toList();
            for (var done : executor.invokeAll(jobs)) {
                try {
                    System.out.println(done.get());
                } catch (ExecutionException e) {
                    System.err.println("FAILED: " + e.getCause()); // one bad file must not hide the others
                }
            }
        }
    }

    // shortcut: base64 holds the whole file in heap, use HttpSource with a pre-signed GET URL above ~20 MB
    static ConvertDocumentRequest request(Path file) throws IOException {
        return ConvertDocumentRequest.builder()
                .source(
                        FileSource.builder()
                                .filename(file.getFileName().toString())
                                .base64String(Base64.getEncoder().encodeToString(Files.readAllBytes(file)))
                                .build())
                .options(OPTIONS)
                // Say it: left out, a server with artifact storage answers with pre-signed URLs instead.
                .target(InBodyTarget.builder().build())
                .build();
    }

    static String describe(Outcome outcome) {
        return switch (outcome) {
            case Outcome.Converted(var doc, var md, var partial, var errors) ->
                    "%s%d items, %d markdown chars, errors=%s"
                            .formatted(
                                    partial ? "PARTIAL: " : "",
                                    DocumentReader.readingOrder(doc).size(),
                                    md.length(),
                                    errors);
            case Outcome.Archived(var zip) -> "zip at " + zip;
            case Outcome.Stored(var artifacts, var failed) -> artifacts.size() + " artifacts, failed=" + failed;
            case Outcome.Failed(var reason, var retryable) -> "FAILED (retryable=" + retryable + "): " + reason;
            case Outcome.Lost(var id) -> "lost task " + id;
            case Outcome.StillRunning(var id) -> "still running as " + id;
        };
    }
}
