package com.example.docling;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.docling.serve.api.convert.request.ConvertDocumentRequest;
import ai.docling.serve.api.convert.request.source.HttpSource;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Scripts docling-serve's HTTP contract, including failures a healthy container will not produce. */
class DoclingGatewayTest {

    record Reply(int status, String type, byte[] body) {
        static Reply json(int status, String body) {
            return new Reply(status, "application/json", body.getBytes(StandardCharsets.UTF_8));
        }
    }

    static final ConversionKey KEY = new ConversionKey("k");
    static final ConvertDocumentRequest REQUEST =
            ConvertDocumentRequest.builder()
                    .source(HttpSource.builder().url(URI.create("https://example.com/a.pdf")).build())
                    .build();
    static final Reply OK =
            Reply.json(200, """
                    {"document":{"filename":"a.pdf","md_content":"# A"},"status":"success","errors":[],
                     "processing_time":0.1,"timings":{},"confidence":{"mean_grade":"good"}}""");

    @TempDir Path dir;
    HttpServer server;
    final AtomicInteger submits = new AtomicInteger();
    final Queue<Reply> submitReplies = new ConcurrentLinkedQueue<>();
    final Queue<Reply> pollReplies = new ConcurrentLinkedQueue<>();
    final Queue<Reply> resultReplies = new ConcurrentLinkedQueue<>();
    final CountDownLatch pollHeld = new CountDownLatch(1);
    volatile boolean holdPolls;
    final ConcurrentHashMap<String, String> ledger = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/v1/convert/source/async", exchange -> {
            exchange.getRequestBody().readAllBytes();
            send(exchange, submitReplies.poll(), status("t" + submits.incrementAndGet(), "pending"));
        });
        server.createContext("/v1/status/poll/", exchange -> {
            if (holdPolls) {
                pollHeld.countDown();
                return; // never answers, like a long poll in progress
            }
            send(exchange, pollReplies.poll(), status("t1", "started"));
        });
        server.createContext("/v1/result/", exchange -> send(exchange, resultReplies.poll(), OK));
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    static void send(com.sun.net.httpserver.HttpExchange exchange, Reply scripted, Reply otherwise)
            throws java.io.IOException {
        Reply reply = scripted != null ? scripted : otherwise;
        exchange.getResponseHeaders().add("Content-Type", reply.type());
        exchange.sendResponseHeaders(reply.status(), reply.body().length);
        exchange.getResponseBody().write(reply.body());
        exchange.close();
    }

    static Reply status(String id, String status) {
        return Reply.json(200, "{\"task_id\":\"%s\",\"task_status\":\"%s\"}".formatted(id, status));
    }

    static Reply failure(boolean retryable) {
        return Reply.json(200, """
                {"task_id":"t1","task_status":"failure","failure":{"category":"capacity","message":"full",
                 "retryable":%s,"phase":"execution","details":{}}}""".formatted(retryable));
    }

    Outcome convert(Duration timeout) throws Exception {
        var gateway =
                new DoclingGateway(
                        URI.create("http://127.0.0.1:" + server.getAddress().getPort()),
                        null,
                        ledger,
                        2,
                        Duration.ofMillis(5));
        return gateway.convert(KEY, REQUEST, dir, timeout, 3);
    }

    Outcome convert() throws Exception {
        return convert(Duration.ofSeconds(10));
    }

    @Test
    void survivesBusyServerAndPollsUntilDone() throws Exception {
        submitReplies.add(Reply.json(503, "{}"));
        pollReplies.add(status("t2", "started"));
        pollReplies.add(Reply.json(503, "{}"));
        pollReplies.add(status("t2", "success"));

        var converted = assertInstanceOf(Outcome.Converted.class, convert());
        assertEquals("# A", converted.markdown());
        assertEquals(2, submits.get());
    }

    @Test
    void resumesKnownTaskInsteadOfSubmittingAgain() throws Exception {
        ledger.put("k", "from-before-the-crash");
        pollReplies.add(status("from-before-the-crash", "success"));

        assertInstanceOf(Outcome.Converted.class, convert());
        assertEquals(0, submits.get());
    }

    @Test
    void resubmitsWhenTheServerForgotTheTask() throws Exception {
        ledger.put("k", "gone");
        pollReplies.add(Reply.json(404, "{\"detail\":\"Task not found.\"}"));
        pollReplies.add(status("t1", "success"));

        assertInstanceOf(Outcome.Converted.class, convert());
        assertEquals(1, submits.get());
        assertEquals("t1", ledger.get("k"));
    }

    @Test
    void retriesOnlyFailuresTheServerCallsRetryable() throws Exception {
        pollReplies.add(failure(true));
        pollReplies.add(failure(false));

        assertEquals(new Outcome.Failed("CAPACITY in EXECUTION: full", false), convert());
        assertEquals(2, submits.get());
    }

    @Test
    void doesNotRetryRejectedRequests() throws Exception {
        submitReplies.add(Reply.json(422, "{\"detail\":\"bad option\"}"));

        assertInstanceOf(Outcome.Failed.class, convert());
        assertEquals(1, submits.get());
    }

    @Test
    void reportsPartialSuccess() throws Exception {
        pollReplies.add(status("t1", "success"));
        resultReplies.add(Reply.json(200, """
                {"document":{"md_content":""},"status":"partial_success",
                 "errors":[{"error_message":"page 7 timed out"}]}"""));

        var converted = assertInstanceOf(Outcome.Converted.class, convert());
        assertTrue(converted.partial());
        assertEquals("page 7 timed out", converted.errors().getFirst());
    }

    @Test
    void streamsZipToDisk() throws Exception {
        byte[] zip = {'P', 'K', 3, 4, 0, (byte) 0xff};
        pollReplies.add(status("t1", "success"));
        resultReplies.add(new Reply(200, "application/zip", zip));

        var archived = assertInstanceOf(Outcome.Archived.class, convert());
        assertArrayEquals(zip, Files.readAllBytes(archived.zip()));
    }

    @Test
    void readsPresignedUrls() throws Exception {
        pollReplies.add(status("t1", "success"));
        resultReplies.add(Reply.json(200, """
                {"num_converted":1,"num_succeeded":1,"num_partially_succeeded":0,"num_failed":0,"processing_time":1,
                 "documents":[{"source_index":0,"source_uri":"a.pdf","filename":"a.pdf","status":"success",
                  "artifacts":[{"artifact_type":"json","mime_type":"application/json","uri":"https://s3/a.json",
                   "url_expires_at":"2026-12-19T10:00:00Z"}]}]}"""));

        assertEquals(new Outcome.Stored(List.of(URI.create("https://s3/a.json")), 0), convert());
    }

    @Test
    void keepsTheTaskIdWhenTheDeadlinePasses() throws Exception {
        assertEquals(new Outcome.StillRunning("t1"), convert(Duration.ofMillis(500)));
        assertEquals("t1", ledger.get("k"));
    }

    @Test
    void interruptCancelsALongPoll() throws Exception {
        holdPolls = true;
        var thrown = new CompletableFuture<Throwable>();
        var worker = Thread.ofVirtual().start(() -> {
            try {
                convert();
                thrown.complete(null);
            } catch (Throwable t) {
                thrown.complete(t);
            }
        });
        assertTrue(pollHeld.await(5, TimeUnit.SECONDS));
        worker.interrupt();
        assertInstanceOf(InterruptedException.class, thrown.get(5, TimeUnit.SECONDS));
    }

    @Test
    void keyChangesWithContentOptionsAndVersion() throws Exception {
        Path a = Files.writeString(dir.resolve("a"), "x");
        Path b = Files.writeString(dir.resolve("b"), "x");
        var key = ConversionKey.of(a, "{}", "v1");
        assertEquals(key, ConversionKey.of(b, "{}", "v1"));
        assertNotEquals(key, ConversionKey.of(a, "{\"do_ocr\":false}", "v1"));
        assertNotEquals(key, ConversionKey.of(a, "{}", "v2"));
        assertNotEquals(key, ConversionKey.of(Files.writeString(b, "y"), "{}", "v1"));
    }
}
