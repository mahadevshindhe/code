package com.example.tikalabs.lab08;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** The tika-server 4.x endpoints most applications need, over the JDK HttpClient. */
final class TikaServerClient {

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final URI baseUri;

    TikaServerClient(URI baseUri) {
        this.baseUri = baseUri;
    }

    String version() throws IOException, InterruptedException {
        return send(request("/version", "text/plain").GET().build());
    }

    String detect(byte[] document, String fileName) throws IOException, InterruptedException {
        // shortcut: assumes a plain ASCII name, encode it per RFC 6266 for user-supplied names
        return send(request("/detect", "text/plain")
                .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(document)).build());
    }

    /** format is text, md, html or xml. Plain /tika, with no format, returns Markdown in 4.x. */
    String content(byte[] document, String format) throws IOException, InterruptedException {
        return put("/tika/" + format, "*/*", document);
    }

    /** JSON metadata for the container only. */
    String metadata(byte[] document) throws IOException, InterruptedException {
        return put("/meta", "application/json", document);
    }

    /** JSON array with one object per document: what RecursiveParserWrapper returns in Lab 04. */
    String recursive(byte[] document) throws IOException, InterruptedException {
        return put("/rmeta/text", "application/json", document);
    }

    private String put(String path, String accept, byte[] body) throws IOException, InterruptedException {
        return send(request(path, accept).PUT(HttpRequest.BodyPublishers.ofByteArray(body)).build());
    }

    private HttpRequest.Builder request(String path, String accept) {
        return HttpRequest.newBuilder(baseUri.resolve(path))
                .timeout(Duration.ofSeconds(60))
                .header("Accept", accept);
    }

    private String send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException(request.method() + " " + request.uri() + " returned "
                    + response.statusCode() + ": " + response.body());
        }
        return response.body();
    }
}
