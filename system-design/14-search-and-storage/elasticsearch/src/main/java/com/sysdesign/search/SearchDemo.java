package com.sysdesign.search;

import java.util.List;

/** Runs every search scenario in order. */
public class SearchDemo {

    public static void main(String[] args) {
        analysis();
        relevance();
        filtersAndFacets();
        nearRealTime();
        updatesAndMerge();
        deepPagination();
    }

    static void analysis() {
        header("1. Analysis: text becomes terms, the same way for documents and queries");
        for (String text : List.of("The Running Shoes, for Trails!", "running shoe trail", "Batteries")) {
            System.out.printf("%-32s -> %s%n", text, Analyzer.analyze(text));
        }
    }

    static SearchIndex catalogue(int shards) {
        SearchIndex index = new SearchIndex(shards);
        index.index(new Doc("p1", "Trail running shoes", "footwear"));
        index.index(new Doc("p2", "Road running shoes with extra cushioning for long marathon training days", "footwear"));
        index.index(new Doc("p3", "Running watch", "electronics"));
        index.index(new Doc("p4", "Leather office shoes", "footwear"));
        index.index(new Doc("p5", "Running socks", "clothing"));
        index.index(new Doc("p6", "Trail map", "books"));
        index.refresh();
        return index;
    }

    static void relevance() {
        header("2. BM25: rare terms and short documents score higher");
        catalogue(1).search("trail running shoe", null, 0, 10).hits()
                .forEach(h -> System.out.printf("%s  %.3f%n", h.id(), h.score()));
    }

    static void filtersAndFacets() {
        header("3. Filter and facets for the query 'running'");
        SearchIndex index = catalogue(3);
        System.out.println("facets:   " + index.search("running", null, 0, 10).facets());
        System.out.println("footwear: " + index.search("running", "footwear", 0, 10).total() + " hits");
    }

    static void nearRealTime() {
        header("4. Near real time: a write is searchable only after a refresh");
        SearchIndex index = new SearchIndex(1);
        index.index(new Doc("p1", "wireless earbuds", "audio"));
        System.out.println("before refresh: " + index.search("earbuds", null, 0, 10).total() + " hits");
        index.refresh();
        System.out.println("after refresh:  " + index.search("earbuds", null, 0, 10).total() + " hits");
    }

    static void updatesAndMerge() {
        header("5. Updates leave dead documents behind until segments are merged");
        SearchIndex index = new SearchIndex(1);
        for (int version = 1; version <= 5; version++) {
            index.index(new Doc("p1", "earbuds v" + version, "audio"));
            index.refresh();
        }
        System.out.println("5 updates of 1 document: " + index.segmentCount() + " segments, " + index.storedDocs() + " stored docs");
        index.merge();
        System.out.println("after merge:             " + index.segmentCount() + " segment, " + index.storedDocs() + " stored doc");
    }

    static void deepPagination() {
        header("6. Deep pagination on 5 shards, 60,000 matches, page size 10");
        SearchIndex index = new SearchIndex(5);
        for (int i = 0; i < 60_000; i++) {
            index.index(new Doc("doc-" + i, "shoes", "footwear"));
        }
        index.refresh();
        System.out.println("from=0:      coordinator sorts " + index.search("shoes", null, 0, 10).collected() + " hits");
        SearchIndex.Page deep = index.search("shoes", null, 9_990, 10);
        System.out.println("from=9990:   coordinator sorts " + deep.collected() + " hits");
        Hit cursor = deep.hits().getLast();
        System.out.println("search_after: coordinator sorts " + index.searchAfter("shoes", null, cursor, 10).collected() + " hits");
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
