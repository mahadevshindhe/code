package com.example.docling;

import ai.docling.core.DoclingDocument;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;

/** Everything a conversion can end as. Callers switch over it without a default branch. */
public sealed interface Outcome {

    /** {@code partial} means some pages failed: decide per use case, never treat it as plain success. */
    record Converted(DoclingDocument document, String markdown, boolean partial, List<String> errors)
            implements Outcome {}

    record Archived(Path zip) implements Outcome {}

    record Stored(List<URI> artifacts, int failedDocuments) implements Outcome {}

    record Failed(String reason, boolean retryable) implements Outcome {}

    /** The server no longer knows the task, e.g. the local engine restarted. Safe to submit again. */
    record Lost(String taskId) implements Outcome {}

    /** Our deadline passed. The server is still working, so keep the id and await it later. */
    record StillRunning(String taskId) implements Outcome {}
}
