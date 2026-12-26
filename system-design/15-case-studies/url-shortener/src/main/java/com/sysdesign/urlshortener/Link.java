package com.sysdesign.urlshortener;

import java.time.Instant;

/** {@code expiresAt} is null for links that never expire. */
public record Link(String code, String longUrl, Instant createdAt, Instant expiresAt, long clicks) {
}
