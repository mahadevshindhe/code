package com.sysdesign.jpa;

/** DTO projection: read-only data, no entity in the persistence context, no dirty checking. */
public record AuthorBookCount(String name, Long books) {
}
