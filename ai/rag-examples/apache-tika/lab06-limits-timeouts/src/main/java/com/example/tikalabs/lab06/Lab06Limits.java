package com.example.tikalabs.lab06;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.xml.sax.SAXException;

import org.apache.tika.config.EmbeddedLimits;
import org.apache.tika.config.OutputLimits;
import org.apache.tika.config.TimeoutLimits;
import org.apache.tika.config.loader.TikaJsonConfig;
import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.metadata.Zip;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.RecursiveParserWrapper;
import org.apache.tika.pipes.api.FetchEmitTuple;
import org.apache.tika.pipes.api.PipesResult;
import org.apache.tika.pipes.api.emitter.EmitKey;
import org.apache.tika.pipes.api.fetcher.FetchKey;
import org.apache.tika.pipes.core.PipesConfig;
import org.apache.tika.pipes.core.PipesException;
import org.apache.tika.pipes.core.PipesParser;
import org.apache.tika.sax.BasicContentHandlerFactory;
import org.apache.tika.sax.BasicContentHandlerFactory.HANDLER_TYPE;
import org.apache.tika.sax.RecursiveParserWrapperHandler;

import com.example.tikalabs.common.Fixtures;
import com.example.tikalabs.common.ForkClasspath;
import com.example.tikalabs.common.PipesConfigs;

public final class Lab06Limits {

    /** What survived, plus the exception that ended the parse (null when it finished). */
    public record Outcome(List<Metadata> documents, Exception failure) {

        public Metadata container() {
            return documents.get(0);
        }
    }

    private Lab06Limits() {
    }

    /** RecursiveParserWrapper records a failure in the metadata and rethrows it; keep both. */
    static Outcome parse(byte[] document, String name, ParseContext context) throws IOException, SAXException {
        RecursiveParserWrapper wrapper = new RecursiveParserWrapper(new AutoDetectParser());
        RecursiveParserWrapperHandler handler = new RecursiveParserWrapperHandler(
                new BasicContentHandlerFactory(HANDLER_TYPE.TEXT, -1));
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, name);
        Exception failure = null;
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            wrapper.parse(tis, handler, metadata, context);
        } catch (TikaException e) {
            failure = e;
        }
        return new Outcome(handler.getMetadataList(), failure);
    }

    static byte[] zipWithOneCorruptEntry() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("broken.pdf", Fixtures.corruptPdf());
        entries.put("good.txt", Fixtures.text("still here"));
        return Fixtures.zip(entries);
    }

    /** Stricter than the defaults, which only look past 1,000,000 characters and allow 1000:1. */
    static ParseContext strictOutput() {
        OutputLimits limits = new OutputLimits();
        limits.setZipBombThreshold(100_000);
        limits.setZipBombRatio(100);
        ParseContext context = new ParseContext();
        context.set(OutputLimits.class, limits);
        return context;
    }

    static ParseContext embedded(int maxDepth, int maxCount) {
        ParseContext context = new ParseContext();
        context.set(EmbeddedLimits.class, new EmbeddedLimits(maxDepth, false, maxCount, false));
        return context;
    }

    static ParseContext totalTimeout(long millis) {
        ParseContext context = new ParseContext();
        context.set(TimeoutLimits.class, new TimeoutLimits(millis, millis));
        return context;
    }

    /** Four attachments that each take {@code millisEach} to parse. */
    static byte[] slowZip(long millisEach) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 1; i <= 4; i++) {
            entries.put("part" + i + ".sleepy", Fixtures.text(Long.toString(millisEach)));
        }
        return Fixtures.zip(entries);
    }

    /**
     * In-process limits are checked between documents, so nothing in this JVM stops a single stuck
     * parser. Pipes runs the parse in a forked JVM and kills that JVM when it makes no progress.
     */
    static PipesResult parseInFork(Path workDir, long sleepMillis, long totalMillis, long progressMillis)
            throws IOException, TikaException, PipesException, InterruptedException {
        Path input = Files.createDirectories(workDir.resolve("in"));
        Files.writeString(input.resolve("stuck.sleepy"), Long.toString(sleepMillis));
        TikaJsonConfig config = PipesConfigs.fileSystem(input, workDir.resolve("out"), totalMillis, progressMillis);
        try (PipesParser parser = PipesParser.load(config, PipesConfig.load(config))) {
            return parser.parse(new FetchEmitTuple("stuck",
                    new FetchKey(PipesConfigs.FETCHER, "stuck.sleepy"),
                    new EmitKey(PipesConfigs.EMITTER, "stuck.sleepy")));
        }
    }

    public static void main(String[] args) throws Exception {
        ForkClasspath.fixForExecJava();
        System.out.println("== Corrupt input");
        System.out.println("corrupt PDF:      "
                + describe(parse(Fixtures.corruptPdf(), "broken.pdf", new ParseContext()).failure()));
        Outcome half = parse(Fixtures.truncated(Fixtures.docx()), "report.docx", new ParseContext());
        System.out.println("half a docx:      " + describe(half.failure())
                + ", " + Zip.SALVAGED.getName() + "=" + half.container().get(Zip.SALVAGED));
        Outcome partial = parse(zipWithOneCorruptEntry(), "mixed.zip", new ParseContext());
        System.out.println("zip with bad PDF: " + describe(partial.failure()));
        for (Metadata m : partial.documents()) {
            System.out.println("  " + m.get(TikaCoreProperties.RESOURCE_NAME_KEY) + " -> "
                    + (m.get(TikaCoreProperties.EMBEDDED_EXCEPTION) == null ? "ok" : "embedded exception recorded"));
        }

        byte[] bomb = Fixtures.gzipBomb(5_000_000);
        System.out.println("\n== Zip bomb: 5,000,000 characters from " + bomb.length + " bytes");
        System.out.println("strict limits:    " + describe(parse(bomb, "bomb.txt.gz", strictOutput()).failure()));

        System.out.println("\n== Deep nesting: 10 zips inside each other");
        Outcome deep = parse(Fixtures.nestedZip(10), "deep.zip", embedded(3, -1));
        System.out.println("maxDepth 3:       " + deep.documents().size() + " documents, depth-limit-reached="
                + deep.container().get(TikaCoreProperties.EMBEDDED_DEPTH_LIMIT_REACHED));

        System.out.println("\n== Total timeout: 4 attachments x 400 ms, 1000 ms allowed");
        Outcome slow = parse(slowZip(400), "slow.zip", totalTimeout(1000));
        System.out.println("parsed " + (slow.documents().size() - 1) + " attachments, task-deadline-reached="
                + slow.container().get(TikaCoreProperties.TASK_DEADLINE_REACHED));

        System.out.println("\n== Stall: one parser silent for 60 s, 2 s allowed without progress");
        long start = System.nanoTime();
        PipesResult result = parseInFork(Files.createTempDirectory("lab06"), 60_000, 30_000, 2_000);
        System.out.printf("fork: status=%s, processCrash=%s, after about %d s%n", result.status(),
                result.isProcessCrash(), (System.nanoTime() - start) / 1_000_000_000L);
    }

    private static String describe(Exception e) {
        return e == null ? "finished" : e.getClass().getSimpleName() + ": " + e.getMessage();
    }
}
