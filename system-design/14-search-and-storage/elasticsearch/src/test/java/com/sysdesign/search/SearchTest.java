package com.sysdesign.search;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SearchTest {

    private static List<String> ids(SearchIndex.Page page) {
        return page.hits().stream().map(Hit::id).toList();
    }

    @Test
    void analyzerNormalisesDocumentsAndQueriesAlike() {
        assertEquals(List.of("running", "shoe", "trail"), Analyzer.analyze("The Running Shoes, for Trails!"));
        assertEquals(Analyzer.analyze("battery"), Analyzer.analyze("BATTERIES"));
        assertEquals(List.of("glass"), Analyzer.analyze("glass"));
        assertTrue(Analyzer.analyze(" the, ").isEmpty());
    }

    @Test
    void rareTermsOutrankCommonOnes() {
        SearchIndex index = new SearchIndex(1);
        index.index(new Doc("common", "red shoe", "c"));
        index.index(new Doc("common2", "blue shoe", "c"));
        index.index(new Doc("rare", "gortex boot", "c"));
        index.refresh();
        assertEquals("rare", ids(index.search("shoe gortex", null, 0, 10)).getFirst());
    }

    @Test
    void shorterDocumentWinsAtEqualTermFrequency() {
        SearchIndex index = new SearchIndex(1);
        index.index(new Doc("long", "shoe one two three four five six seven", "c"));
        index.index(new Doc("short", "shoe one", "c"));
        index.refresh();
        assertEquals(List.of("short", "long"), ids(index.search("shoe", null, 0, 10)));
    }

    @Test
    void filterAndFacetsCoverAllShards() {
        SearchIndex index = SearchDemo.catalogue(3);
        var all = index.search("running", null, 0, 1);
        assertEquals(4, all.total());
        assertEquals(Map.of("footwear", 2L, "electronics", 1L, "clothing", 1L), all.facets());
        assertEquals(List.of("p3"), ids(index.search("running", "electronics", 0, 10)));
    }

    @Test
    void writesUpdatesAndDeletesBecomeVisibleOnRefresh() {
        SearchIndex index = new SearchIndex(1);
        index.index(new Doc("p1", "earbuds", "audio"));
        assertEquals(0, index.search("earbuds", null, 0, 10).total());
        index.refresh();
        assertEquals(1, index.search("earbuds", null, 0, 10).total());

        index.index(new Doc("p1", "headphones", "audio"));
        assertEquals(1, index.search("earbuds", null, 0, 10).total(), "old copy visible until refresh");
        index.refresh();
        assertEquals(0, index.search("earbuds", null, 0, 10).total());
        assertEquals(1, index.search("headphones", null, 0, 10).total());

        index.delete("p1");
        index.refresh();
        assertEquals(0, index.search("headphones", null, 0, 10).total());
    }

    @Test
    void documentDeletedBeforeRefreshNeverAppears() {
        SearchIndex index = new SearchIndex(1);
        index.index(new Doc("p1", "earbuds", "audio"));
        index.delete("p1");
        index.refresh();
        assertEquals(0, index.search("earbuds", null, 0, 10).total());
    }

    @Test
    void mergeReclaimsDeletedDocuments() {
        SearchIndex index = new SearchIndex(1);
        for (int i = 0; i < 3; i++) {
            index.index(new Doc("p1", "earbuds", "audio"));
            index.refresh();
        }
        assertEquals(3, index.storedDocs());
        index.merge();
        assertEquals(1, index.storedDocs());
        assertEquals(1, index.segmentCount());
        assertEquals(1, index.search("earbuds", null, 0, 10).total());
    }

    @Test
    void cursorPagingReturnsTheSamePagesAsOffsetPagingForLessWork() {
        SearchIndex index = new SearchIndex(4);
        for (int i = 0; i < 95; i++) {
            index.index(new Doc("d" + i, "shoe " + "x ".repeat(i % 7), "c"));
        }
        index.refresh();
        List<String> byOffset = new ArrayList<>();
        List<String> byCursor = new ArrayList<>();
        Hit cursor = null;
        for (int from = 0; from < 100; from += 10) {
            byOffset.addAll(ids(index.search("shoe", null, from, 10)));
            var page = index.searchAfter("shoe", null, cursor, 10);
            assertTrue(page.collected() <= 40, "at most size x shards");
            byCursor.addAll(ids(page));
            cursor = page.hits().getLast();
        }
        assertEquals(95, byCursor.size());
        assertEquals(byOffset, byCursor);
    }
}
