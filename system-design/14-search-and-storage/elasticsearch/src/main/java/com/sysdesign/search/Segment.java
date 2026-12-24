package com.sysdesign.search;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An immutable mini inverted index, like a Lucene segment. Documents are never changed in place:
 * a delete only flips a bit, and the space is reclaimed when segments are merged.
 */
final class Segment {

    /** "Term occurs {@code freq} times in document number {@code doc} of this segment." */
    record Posting(int doc, int freq) {
    }

    private final List<Doc> docs;
    private final int[] lengths;
    private final Map<String, List<Posting>> postings = new HashMap<>();
    private final BitSet deleted = new BitSet();

    Segment(Collection<Doc> source) {
        docs = List.copyOf(source);
        lengths = new int[docs.size()];
        for (int d = 0; d < docs.size(); d++) {
            List<String> terms = Analyzer.analyze(docs.get(d).text());
            lengths[d] = terms.size();
            Map<String, Integer> freqs = new HashMap<>();
            terms.forEach(t -> freqs.merge(t, 1, Integer::sum));
            for (var e : freqs.entrySet()) {
                postings.computeIfAbsent(e.getKey(), t -> new ArrayList<>()).add(new Posting(d, e.getValue()));
            }
        }
    }

    void markDeleted(Set<String> ids) {
        for (int d = 0; d < docs.size(); d++) {
            if (ids.contains(docs.get(d).id())) {
                deleted.set(d);
            }
        }
    }

    List<Posting> postings(String term) {
        return postings.getOrDefault(term, List.of());
    }

    boolean isLive(int doc) {
        return !deleted.get(doc);
    }

    Doc doc(int doc) {
        return docs.get(doc);
    }

    int length(int doc) {
        return lengths[doc];
    }

    /** Number of documents including deleted ones. */
    int maxDoc() {
        return docs.size();
    }

    long totalLength() {
        long sum = 0;
        for (int l : lengths) {
            sum += l;
        }
        return sum;
    }

    List<Doc> liveDocs() {
        List<Doc> live = new ArrayList<>();
        for (int d = 0; d < docs.size(); d++) {
            if (isLive(d)) {
                live.add(docs.get(d));
            }
        }
        return live;
    }
}
