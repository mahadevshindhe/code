package com.sysdesign.urlshortener;

import java.net.URI;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LinkController {

    public record CreateRequest(String url, String alias, Integer expiresInDays) {
    }

    public record LinkResponse(String code, String shortUrl, String longUrl, Instant createdAt, Instant expiresAt,
                               long clicks) {
    }

    private final LinkService links;
    private final ClickCounter clicks;
    private final String baseUrl;

    public LinkController(LinkService links, ClickCounter clicks, @Value("${app.base-url}") String baseUrl) {
        this.links = links;
        this.clicks = clicks;
        this.baseUrl = baseUrl;
    }

    @PostMapping("/api/links")
    public ResponseEntity<LinkResponse> create(@RequestBody CreateRequest request) {
        Link link = links.create(request.url(), request.alias(), request.expiresInDays());
        return ResponseEntity.created(URI.create("/api/links/" + link.code())).body(toResponse(link));
    }

    @GetMapping("/api/links/{code}")
    public LinkResponse get(@PathVariable String code) {
        return toResponse(links.get(code));
    }

    /** The pattern has no dot, so files such as /index.html still reach the static resource handler. */
    @GetMapping("/{code:[A-Za-z0-9_-]{4,32}}")
    public ResponseEntity<Void> redirect(@PathVariable String code) {
        String longUrl = links.resolve(code);
        clicks.record(code);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(longUrl)).build();
    }

    private LinkResponse toResponse(Link link) {
        return new LinkResponse(link.code(), baseUrl + "/" + link.code(), link.longUrl(), link.createdAt(),
                link.expiresAt(), link.clicks());
    }
}
