package com.example.docling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.docling.serve.api.chunk.request.HierarchicalChunkDocumentRequest;
import ai.docling.serve.client.DoclingServeClient;
import ai.docling.testcontainers.serve.DoclingServeContainer;
import ai.docling.testcontainers.serve.config.DoclingServeContainerConfig;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * {@code mvn verify -Pit}. Runs the layout model on CPU, so give Docker at least 8 GB.
 *
 * <p>The image is newer than the v1.42.0 docling-java defaults to: 1.43.0 is the first that renders fonts
 * a PDF does not embed, which the PDF below relies on.
 */
class DoclingServeIT {

    static final DoclingServeContainer DOCLING =
            new DoclingServeContainer(
                            DoclingServeContainerConfig.builder()
                                    .image("ghcr.io/docling-project/docling-serve-cpu:v1.43.0")
                                    .apiKey("test-key")
                                    .containerEnv("DOCLING_SERVE_ENG_LOC_NUM_WORKERS", "1")
                                    .startupTimeout(Duration.ofMinutes(5))
                                    .build())
                    // The module waits for /health, which answers before the models are loaded.
                    .waitingFor(Wait.forHttp("/ready").withStartupTimeout(Duration.ofMinutes(5)));

    @TempDir static Path dir;
    static Path pdf;

    @BeforeAll
    static void start() throws Exception {
        pdf = Files.write(dir.resolve("two-columns.pdf"), twoColumnPdf());
        DOCLING.start();
    }

    @AfterAll
    static void stop() {
        DOCLING.stop();
    }

    @Test
    void convertsAPdfInReadingOrderWithProvenance() throws Exception {
        var gateway =
                new DoclingGateway(
                        URI.create(DOCLING.getApiUrl()),
                        "test-key",
                        new ConcurrentHashMap<>(),
                        1,
                        Duration.ofSeconds(1));
        var outcome =
                gateway.convert(
                        ConversionKey.of(pdf, "", "v1.43.0"), Main.request(pdf), dir, Duration.ofMinutes(5), 1);

        var converted = assertInstanceOf(Outcome.Converted.class, outcome, outcome::toString);
        assertFalse(converted.partial());
        var items = DocumentReader.readingOrder(converted.document());
        var text = String.join(" ", items.stream().map(DocumentReader.Located::text).toList());
        assertTrue(text.indexOf("left 6") < text.indexOf("right 1"), text);
        assertTrue(items.stream().allMatch(i -> i.page() == 1 && i.box() != null));
    }

    @Test
    void chunksKeepPagesAndItemRefs() throws Exception {
        var docling =
                DoclingServeClient.builder()
                        .baseUrl(DOCLING.getApiUrl())
                        .apiKey("test-key")
                        .readTimeout(Duration.ofMinutes(3))
                        .build();
        var response =
                docling.chunkSourceWithHierarchicalChunker(
                        HierarchicalChunkDocumentRequest.builder()
                                .sources(Main.request(pdf).getSources())
                                .build());

        assertFalse(response.getChunks().isEmpty());
        response.getChunks().forEach(chunk -> {
            assertEquals(List.of(1), chunk.getPageNumbers());
            assertFalse(chunk.getDocItems().isEmpty());
        });
    }

    /** A minimal one-page PDF with two columns of six lines, drawn row by row as many generators do. */
    static byte[] twoColumnPdf() {
        var lines = new StringBuilder("BT /F1 11 Tf\n");
        for (int i = 1; i <= 6; i++) {
            int y = 720 - 14 * i;
            lines.append("1 0 0 1 60 %d Tm (This is the text of left %d in column) Tj\n".formatted(y, i));
            lines.append("1 0 0 1 330 %d Tm (This is the text of right %d in column) Tj\n".formatted(y, i));
        }
        var content = lines.append("ET").toString();
        var objects =
                List.of(
                        "<</Type/Catalog/Pages 2 0 R>>",
                        "<</Type/Pages/Kids[3 0 R]/Count 1>>",
                        "<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]/Contents 4 0 R"
                                + "/Resources<</Font<</F1 5 0 R>>>>>>",
                        "<</Length %d>>\nstream\n%s\nendstream".formatted(content.length(), content),
                        "<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>");
        var pdf = new StringBuilder("%PDF-1.4\n");
        var offsets = new ArrayList<Integer>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(pdf.length());
            pdf.append("%d 0 obj\n%s\nendobj\n".formatted(i + 1, objects.get(i)));
        }
        int xref = pdf.length();
        pdf.append("xref\n0 6\n0000000000 65535 f \n");
        offsets.forEach(o -> pdf.append("%010d 00000 n \n".formatted(o)));
        pdf.append("trailer<</Size 6/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF".formatted(xref));
        return pdf.toString().getBytes(StandardCharsets.US_ASCII);
    }
}
