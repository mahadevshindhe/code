package com.sysdesign.versioning.strategy;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the API version a request asks for, wherever the client put it:
 * <pre>
 * URI path     GET /v2/customers/1
 * media type   Accept: application/vnd.shop.v2+json
 * header       API-Version: 2
 * query param  GET /customers/1?version=2
 * </pre>
 * A real API picks one; this resolver accepts all four so the demo can compare them.
 */
public final class VersionResolver {

    public enum Strategy { URI_PATH, MEDIA_TYPE, HEADER, QUERY_PARAM, DEFAULT }

    public record Resolution(int version, Strategy strategy, String path) {
    }

    /** Thrown for versions that never existed (400/406) or were retired (410 Gone). */
    public static final class VersionException extends RuntimeException {
        private final int status;

        public VersionException(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private static final Pattern PATH = Pattern.compile("/v(\\d+)(/.*)");
    private static final Pattern MEDIA = Pattern.compile("application/vnd\\.shop\\.v(\\d+)\\+json");

    private final Set<Integer> supported;
    private final Set<Integer> retired;
    private final int defaultVersion;

    /** defaultVersion applies when the client names no version; pin it, never let it float to "latest". */
    public VersionResolver(Set<Integer> supported, Set<Integer> retired, int defaultVersion) {
        this.supported = new TreeSet<>(supported);
        this.retired = retired;
        this.defaultVersion = defaultVersion;
    }

    /** Header names in {@code headers} must be lower case. */
    public Resolution resolve(String path, Map<String, String> query, Map<String, String> headers) {
        Matcher m = PATH.matcher(path);
        if (m.matches()) {
            return check(new Resolution(Integer.parseInt(m.group(1)), Strategy.URI_PATH, m.group(2)), 404);
        }
        String accept = headers.get("accept");
        if (accept != null) {
            Matcher media = MEDIA.matcher(accept);
            if (media.find()) {
                return check(new Resolution(Integer.parseInt(media.group(1)), Strategy.MEDIA_TYPE, path), 406);
            }
        }
        if (headers.containsKey("api-version")) {
            return check(new Resolution(parse(headers.get("api-version")), Strategy.HEADER, path), 400);
        }
        if (query.containsKey("version")) {
            return check(new Resolution(parse(query.get("version")), Strategy.QUERY_PARAM, path), 400);
        }
        return new Resolution(defaultVersion, Strategy.DEFAULT, path);
    }

    private Resolution check(Resolution r, int unknownStatus) {
        if (retired.contains(r.version())) {
            throw new VersionException(410, "API version " + r.version() + " was retired; use one of " + supported);
        }
        if (!supported.contains(r.version())) {
            throw new VersionException(unknownStatus, "API version " + r.version() + " does not exist; supported: " + supported);
        }
        return r;
    }

    private static int parse(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new VersionException(400, "API version must be a number, got '" + value + "'");
        }
    }
}
