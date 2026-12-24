package com.sysdesign.search;

/** {@code text} is analyzed for full-text search; {@code category} is an exact "keyword" for filters and facets. */
public record Doc(String id, String text, String category) {
}
