package com.sysdesign.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * An index split into shards. A document lives on {@code hash(id) % shards}; a search is sent to every
 * shard (scatter) and the coordinating node merges the partial results (gather).
 */
public final class SearchIndex {

    /** {@code collected} is how many hits the coordinator had to receive and sort for this page. */
    public record Page(List<Hit> hits, long total, Map<String, Long> facets, int collected) {
    }

    private final List<Shard> shards;

    public SearchIndex(int shardCount) {
        shards = Stream.generate(Shard::new).limit(shardCount).toList();
    }

    public void index(Doc doc) {
        shardFor(doc.id()).index(doc);
    }

    public void delete(String id) {
        shardFor(id).delete(id);
    }

    public void refresh() {
        shards.forEach(Shard::refresh);
    }

    public void merge() {
        shards.forEach(Shard::merge);
    }

    /** Offset paging: any shard could hold the whole page, so each must return its top {@code from + size}. */
    public Page search(String query, String category, int from, int size) {
        return gather(query, category, null, from, size);
    }

    /** Cursor paging: every shard skips past {@code after} itself and returns only {@code size} hits. */
    public Page searchAfter(String query, String category, Hit after, int size) {
        return gather(query, category, after, 0, size);
    }

    private Page gather(String query, String category, Hit after, int from, int size) {
        List<Hit> collected = new ArrayList<>();
        Map<String, Long> facets = new TreeMap<>();
        long total = 0;
        for (Shard shard : shards) {
            Shard.Result r = shard.search(query, category, after, from + size);
            collected.addAll(r.top());
            total += r.total();
            r.facets().forEach((k, n) -> facets.merge(k, n, Long::sum));
        }
        List<Hit> page = collected.stream().sorted(Hit.BEST_FIRST).skip(from).limit(size).toList();
        return new Page(page, total, facets, collected.size());
    }

    public int segmentCount() {
        return shards.stream().mapToInt(Shard::segmentCount).sum();
    }

    public int storedDocs() {
        return shards.stream().mapToInt(Shard::storedDocs).sum();
    }

    private Shard shardFor(String id) {
        return shards.get(Math.floorMod(id.hashCode(), shards.size()));
    }
}
