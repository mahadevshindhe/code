package com.sysdesign.search;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One shard = one Lucene index. Writes go to an in-memory buffer and become searchable only when
 * {@link #refresh()} turns the buffer into a segment: that delay is why search is "near" real time.
 * Durability (the translog) is not modelled.
 */
public final class Shard {

    /** Best hits of this shard, plus total and per-category counts over all matches. */
    record Result(List<Hit> top, long total, Map<String, Long> facets) {
    }

    private static final double K1 = 1.2;  // how fast repeated terms stop adding score
    private static final double B = 0.75;  // how strongly long documents are penalised

    private final Map<String, Doc> buffer = new LinkedHashMap<>();
    private final Set<String> pendingDeletes = new HashSet<>();
    private List<Segment> segments = new ArrayList<>();

    /** Insert or replace. An update is a delete of the old copy plus an insert of the new one. */
    void index(Doc doc) {
        pendingDeletes.add(doc.id());
        buffer.put(doc.id(), doc);
    }

    void delete(String id) {
        pendingDeletes.add(id);
        buffer.remove(id);
    }

    void refresh() {
        segments.forEach(s -> s.markDeleted(pendingDeletes));
        if (!buffer.isEmpty()) {
            segments.add(new Segment(buffer.values()));
        }
        buffer.clear();
        pendingDeletes.clear();
    }

    /** Rewrites all segments into one, dropping deleted documents for good. */
    void merge() {
        List<Doc> live = segments.stream().flatMap(s -> s.liveDocs().stream()).toList();
        segments = new ArrayList<>();
        if (!live.isEmpty()) {
            segments.add(new Segment(live));
        }
    }

    /**
     * Documents containing any query term, ranked by BM25. As in Lucene, the statistics are local to
     * the shard and still count deleted documents until a merge.
     *
     * @param category exact filter, or null for all
     * @param after    return only hits that rank after this one, or null to start at the top
     */
    Result search(String query, String category, Hit after, int limit) {
        long docCount = segments.stream().mapToLong(Segment::maxDoc).sum();
        double avgLength = (double) segments.stream().mapToLong(Segment::totalLength).sum() / Math.max(1, docCount);

        Map<String, Double> scores = new HashMap<>();
        Map<String, Doc> matches = new HashMap<>();
        for (String term : new HashSet<>(Analyzer.analyze(query))) {
            long docFreq = segments.stream().mapToLong(s -> s.postings(term).size()).sum();
            double idf = Math.log(1 + (docCount - docFreq + 0.5) / (docFreq + 0.5));
            for (Segment s : segments) {
                for (Segment.Posting p : s.postings(term)) {
                    Doc doc = s.doc(p.doc());
                    if (!s.isLive(p.doc()) || (category != null && !category.equals(doc.category()))) {
                        continue;
                    }
                    double lengthNorm = 1 - B + B * s.length(p.doc()) / avgLength;
                    scores.merge(doc.id(), idf * p.freq() / (p.freq() + K1 * lengthNorm), Double::sum);
                    matches.put(doc.id(), doc);
                }
            }
        }

        Map<String, Long> facets = new HashMap<>();
        matches.values().forEach(d -> facets.merge(d.category(), 1L, Long::sum));
        List<Hit> top = scores.entrySet().stream()
                .map(e -> new Hit(e.getKey(), e.getValue()))
                .filter(h -> after == null || Hit.BEST_FIRST.compare(h, after) > 0)
                .sorted(Hit.BEST_FIRST)
                .limit(limit)
                .toList();
        return new Result(top, matches.size(), facets);
    }

    int segmentCount() {
        return segments.size();
    }

    /** Documents on disk, including deleted ones that were not merged away yet. */
    int storedDocs() {
        return segments.stream().mapToInt(Segment::maxDoc).sum();
    }
}
