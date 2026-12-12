package com.sysdesign.rest.pagination;

import java.util.ArrayList;
import java.util.List;

/**
 * A newest-first feed paged two ways while new posts keep arriving.
 * Offset paging repeats items and scans more rows the deeper you go; keyset (cursor) paging does neither.
 */
public final class FeedPagination {

    public record Page(List<Integer> ids, int rowsScanned) {
    }

    // Stored oldest first (cheap appends); the feed reads it backwards.
    private final List<Integer> posts = new ArrayList<>();
    private int nextId = 1;

    public FeedPagination(int initialPosts) {
        for (int i = 0; i < initialPosts; i++) {
            publish();
        }
    }

    public void publish() {
        posts.add(nextId++);
    }

    /** SELECT ... ORDER BY id DESC LIMIT ? OFFSET ?: the database reads and discards {@code offset} rows. */
    public Page byOffset(int offset, int limit) {
        int end = Math.min(offset + limit, posts.size());
        List<Integer> ids = new ArrayList<>();
        for (int i = offset; i < end; i++) {
            ids.add(posts.get(posts.size() - 1 - i));
        }
        return new Page(ids, end);
    }

    /** SELECT ... WHERE id < ? ORDER BY id DESC LIMIT ?: an index seek straight to the cursor. */
    public Page byCursor(Integer beforeId, int limit) {
        // Ids equal positions + 1, so the "index seek" is arithmetic here.
        int start = beforeId == null ? posts.size() - 1 : Math.min(beforeId - 2, posts.size() - 1);
        List<Integer> ids = new ArrayList<>();
        for (int i = start; i >= 0 && ids.size() < limit; i--) {
            ids.add(posts.get(i));
        }
        return new Page(ids, ids.size());
    }
}
