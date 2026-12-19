package com.example.docling;

import ai.docling.serve.api.DoclingServeApi;
import ai.docling.serve.api.convert.request.ConvertDocumentRequest;
import ai.docling.serve.api.convert.response.ArtifactRef;
import ai.docling.serve.api.convert.response.ConvertDocumentResponse;
import ai.docling.serve.api.convert.response.ErrorItem;
import ai.docling.serve.api.convert.response.InBodyConvertDocumentResponse;
import ai.docling.serve.api.convert.response.PreSignedUrlConvertDocumentResponse;
import ai.docling.serve.api.convert.response.PreSignedUrlConvertResponse;
import ai.docling.serve.api.convert.response.ZipArchiveConvertDocumentResponse;
import ai.docling.serve.api.task.request.TaskResultRequest;
import ai.docling.serve.api.task.request.TaskStatusPollRequest;
import ai.docling.serve.api.task.response.TaskStatusPollResponse;
import ai.docling.serve.client.DoclingServeClient;
import ai.docling.serve.client.DoclingServeClientException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import tools.jackson.databind.json.JsonMapper;

/**
 * Durable-task client for docling-serve. Blocking on purpose: run it on virtual threads.
 *
 * <p>Submission uses the JDK client because docling-java's convertSourceAsync only logs the task id,
 * and without the id a crashed caller cannot pick its conversion up again.
 */
public final class DoclingGateway {

    private static final Duration LONG_POLL = Duration.ofSeconds(20);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final URI baseUrl;
    private final String apiKey;
    private final HttpClient http;
    private final DoclingServeApi docling;
    // shortcut: a ConcurrentHashMap covers one JVM, use a table keyed by ConversionKey for several replicas
    private final ConcurrentMap<String, String> taskIdsByKey;
    private final Semaphore inFlight;
    private final Duration retryBase;

    /** {@code apiKey} may be null when the server has none. */
    public DoclingGateway(
            URI baseUrl,
            String apiKey,
            ConcurrentMap<String, String> taskIdsByKey,
            int maxInFlight,
            Duration retryBase) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.taskIdsByKey = taskIdsByKey;
        this.inFlight = new Semaphore(maxInFlight);
        this.retryBase = retryBase;
        this.http =
                HttpClient.newBuilder()
                        // docling-java forces 1.1 too: the JDK's HTTP/2 upgrade request fails on FastAPI.
                        .version(HttpClient.Version.HTTP_1_1)
                        .connectTimeout(Duration.ofSeconds(5))
                        .build();
        this.docling =
                DoclingServeClient.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .connectTimeout(Duration.ofSeconds(5))
                        // The default is 30 s. It must exceed LONG_POLL and the time to build a big result.
                        .readTimeout(Duration.ofMinutes(2))
                        .build();
    }

    /** Submits at most {@code maxAttempts} times, and resumes a known task instead of submitting it again. */
    public Outcome convert(
            ConversionKey key, ConvertDocumentRequest request, Path zipDir, Duration timeout, int maxAttempts)
            throws IOException, InterruptedException {
        inFlight.acquire();
        try {
            Instant deadline = Instant.now().plus(timeout);
            Outcome last = new Outcome.Failed("maxAttempts must be at least 1", false);
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                String taskId = taskIdsByKey.get(key.value());
                if (taskId == null) {
                    switch (submit(request)) {
                        case Submission.Accepted(var id) -> {
                            taskId = id;
                            taskIdsByKey.put(key.value(), id); // before polling, so a crash can resume
                        }
                        case Submission.Refused(var reason, var retryable) -> {
                            last = new Outcome.Failed(reason, retryable);
                            if (!retryable) {
                                return last;
                            }
                            Thread.sleep(backoff(attempt));
                            continue;
                        }
                    }
                }
                last = await(taskId, zipDir, deadline);
                switch (last) {
                    case Outcome.Converted _, Outcome.Archived _, Outcome.Stored _, Outcome.StillRunning _ -> {
                        return last;
                    }
                    case Outcome.Failed(_, var retryable) when !retryable -> {
                        return last;
                    }
                    case Outcome.Failed _, Outcome.Lost _ -> {
                        taskIdsByKey.remove(key.value(), taskId);
                        Thread.sleep(backoff(attempt));
                    }
                }
            }
            return last;
        } finally {
            inFlight.release();
        }
    }

    private sealed interface Submission {
        record Accepted(String taskId) implements Submission {}

        record Refused(String reason, boolean retryable) implements Submission {}
    }

    private Submission submit(ConvertDocumentRequest body) throws InterruptedException {
        var request =
                HttpRequest.newBuilder(baseUrl.resolve("/v1/convert/source/async"))
                        .timeout(Duration.ofSeconds(60))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body)));
        if (apiKey != null) {
            request.header("X-Api-Key", apiKey);
        }
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            // The server may have queued it already: submitting again costs compute, not correctness.
            return new Submission.Refused("submit: " + e, true);
        }
        return switch (response.statusCode()) {
            case 200 ->
                    new Submission.Accepted(JSON.readTree(response.body()).required("task_id").asString());
            case 429, 502, 503, 504 ->
                    new Submission.Refused("server busy: HTTP " + response.statusCode(), true);
            default ->
                    new Submission.Refused("HTTP " + response.statusCode() + ": " + response.body(), false);
        };
    }

    private Outcome await(String taskId, Path zipDir, Instant deadline)
            throws IOException, InterruptedException {
        var poll = TaskStatusPollRequest.builder().taskId(taskId).waitTime(LONG_POLL).build();
        var result = TaskResultRequest.builder().taskId(taskId).build();
        try {
            while (Instant.now().isBefore(deadline)) {
                TaskStatusPollResponse status = getWithRetry(() -> docling.pollTaskStatus(poll), deadline);
                switch (status.getTaskStatus()) {
                    case SUCCESS -> {
                        return toOutcome(
                                getWithRetry(() -> docling.convertTaskResult(result), deadline), taskId, zipDir);
                    }
                    case FAILURE -> {
                        var failure = status.getFailure();
                        return failure == null
                                ? new Outcome.Failed(String.valueOf(status.getErrorMessage()), false)
                                : new Outcome.Failed(
                                        "%s in %s: %s"
                                                .formatted(
                                                        failure.getCategory(),
                                                        failure.getPhase(),
                                                        failure.getMessage()),
                                        failure.isRetryable());
                    }
                    // Only the Ray engine holds the poll for LONG_POLL. Local and RQ answer at once.
                    case PENDING, STARTED -> Thread.sleep(retryBase);
                }
            }
            return new Outcome.StillRunning(taskId);
        } catch (DoclingServeClientException e) {
            if (e.getStatusCode() == 404) {
                return new Outcome.Lost(taskId);
            }
            // A transient error only gets here once the deadline leaves no room for another try.
            return isTransient(e) ? new Outcome.StillRunning(taskId) : new Outcome.Failed(e.getMessage(), false);
        }
    }

    private static Outcome toOutcome(ConvertDocumentResponse response, String taskId, Path zipDir)
            throws IOException {
        return switch (response) {
            case InBodyConvertDocumentResponse r -> {
                var errors = r.getErrors().stream().map(ErrorItem::getErrorMessage).toList();
                yield switch (r.getStatus()) {
                    case "success", "partial_success" ->
                            new Outcome.Converted(
                                    r.getDocument().getJsonContent(),
                                    r.getDocument().getMarkdownContent(),
                                    r.getStatus().equals("partial_success"),
                                    errors);
                    default -> new Outcome.Failed(r.getStatus() + ": " + errors, false);
                };
            }
            case ZipArchiveConvertDocumentResponse r -> {
                // Named by task id: the file name in the response is remote input.
                Path part = zipDir.resolve(taskId + ".part");
                try (var in = r.getInputStream()) {
                    Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                }
                yield new Outcome.Archived(
                        Files.move(part, zipDir.resolve(taskId + ".zip"), StandardCopyOption.REPLACE_EXISTING));
            }
            case PreSignedUrlConvertResponse r ->
                    new Outcome.Stored(
                            r.getDocuments().stream()
                                    .flatMap(d -> d.getArtifacts().stream())
                                    .map(ArtifactRef::getUri)
                                    .toList(),
                            r.getNumFailed());
            case PreSignedUrlConvertDocumentResponse r -> new Outcome.Stored(List.of(), r.getNumFailed());
        };
    }

    /** Only for GETs: status and result reads are safe to repeat. */
    private <T> T getWithRetry(Supplier<T> call, Instant deadline) throws InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try {
                return call.get();
            } catch (DoclingServeClientException e) {
                // docling-java wraps the interrupt and drops the flag, so unwrap it here.
                if (e.getCause() instanceof InterruptedException) {
                    throw new InterruptedException();
                }
                Duration wait = backoff(attempt);
                if (!isTransient(e) || Instant.now().plus(wait).isAfter(deadline)) {
                    throw e;
                }
                Thread.sleep(wait);
            }
        }
    }

    private static boolean isTransient(DoclingServeClientException e) {
        return switch (e.getStatusCode()) {
            case -1 -> e.getCause() instanceof IOException; // no HTTP response at all
            case 429, 502, 503, 504 -> true;
            default -> false;
        };
    }

    /** Exponential, capped at 30 s, with full jitter so a recovering server is not stampeded. */
    private Duration backoff(int attempt) {
        long cap = Math.min(30_000, retryBase.toMillis() << Math.min(attempt, 10));
        return Duration.ofMillis(ThreadLocalRandom.current().nextLong(cap + 1));
    }
}
