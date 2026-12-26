package com.sysdesign.urlshortener;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LinkService {

    private static final Logger log = LoggerFactory.getLogger(LinkService.class);
    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9_-]{4,32}");
    private static final int MAX_URL_LENGTH = 2048;
    private static final int MAX_EXPIRY_DAYS = 3650;
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    private final LinkRepository links;
    private final ShortCodes codes;
    private final StringRedisTemplate redis;

    public LinkService(LinkRepository links, ShortCodes codes, StringRedisTemplate redis) {
        this.links = links;
        this.codes = codes;
        this.redis = redis;
    }

    public Link create(String url, String alias, Integer expiresInDays) {
        String longUrl = validUrl(url);
        if (expiresInDays != null && (expiresInDays < 1 || expiresInDays > MAX_EXPIRY_DAYS)) {
            throw badRequest("expiresInDays must be between 1 and " + MAX_EXPIRY_DAYS);
        }
        if (alias != null) {
            // "error" is Spring Boot's own error path, so a link with that name could never open.
            if (!ALIAS.matcher(alias).matches() || alias.equals("error")) {
                throw badRequest("alias must be 4-32 letters, digits, '-' or '_', and not a reserved word");
            }
            return links.insert(alias, longUrl, expiresInDays)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "alias is already taken"));
        }
        // Generated codes never collide with each other, but one can match an existing custom alias.
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            Optional<Link> created = links.insert(codes.encode(links.nextId()), longUrl, expiresInDays);
            if (created.isPresent()) {
                return created.get();
            }
        }
        throw new IllegalStateException("No free code after " + MAX_ATTEMPTS + " attempts");
    }

    public Link get(String code) {
        return links.find(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no such link"));
    }

    /** Cache-aside. Links never change, so cached entries never need invalidating. */
    public String resolve(String code) {
        String cached = readCache(code);
        if (cached != null) {
            return cached;
        }
        Link link = get(code);
        Duration ttl = CACHE_TTL;
        if (link.expiresAt() != null) {
            Duration remaining = Duration.between(Instant.now(), link.expiresAt());
            if (!remaining.isPositive()) {
                throw new ResponseStatusException(HttpStatus.GONE, "this link has expired");
            }
            // The cache entry must not outlive the link.
            ttl = remaining.compareTo(ttl) < 0 ? remaining : ttl;
        }
        writeCache(code, link.longUrl(), ttl);
        return link.longUrl();
    }

    private String readCache(String code) {
        try {
            return redis.opsForValue().get("url:" + code);
        } catch (DataAccessException e) {
            log.warn("Cache read failed, using the database: {}", e.getMessage());
            return null;
        }
    }

    private void writeCache(String code, String longUrl, Duration ttl) {
        try {
            redis.opsForValue().set("url:" + code, longUrl, ttl);
        } catch (DataAccessException e) {
            log.warn("Cache write failed: {}", e.getMessage());
        }
    }

    private static String validUrl(String url) {
        if (url == null || url.isBlank()) {
            throw badRequest("url is required");
        }
        try {
            URI uri = new URI(url.strip());
            String ascii = uri.toASCIIString(); // it ends up in a Location header
            boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            if (http && uri.getHost() != null && ascii.length() <= MAX_URL_LENGTH) {
                return ascii;
            }
        } catch (URISyntaxException e) {
            // reported below
        }
        throw badRequest("url must be a valid http or https address of at most " + MAX_URL_LENGTH + " characters");
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }
}
