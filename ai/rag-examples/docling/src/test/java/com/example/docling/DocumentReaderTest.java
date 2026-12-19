package com.example.docling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.docling.core.DoclingDocument;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class DocumentReaderTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    /** Two columns, two paragraphs each. Sorting by height interleaves them; the body tree does not. */
    @Test
    void readingOrderIsNotTopToBottomOrder() {
        var doc = JSON.readValue("""
                {"schema_name":"DoclingDocument","version":"1.0.0","name":"two-col",
                 "body":{"self_ref":"#/body","label":"unspecified","name":"_root_","children":[
                   {"$ref":"#/texts/2"},{"$ref":"#/texts/0"},{"$ref":"#/texts/3"},{"$ref":"#/texts/1"}]},
                 "texts":[%s,%s,%s,%s]}""".formatted(
                        text(0, "L2", 50, 400), text(1, "R2", 300, 390),
                        text(2, "L1", 50, 700), text(3, "R1", 300, 690)),
                DoclingDocument.class);

        var items = DocumentReader.readingOrder(doc);
        assertEquals(List.of("L1", "L2", "R1", "R2"), texts(items));

        // BOTTOMLEFT origin: a larger t is higher on the page.
        var byHeight =
                items.stream()
                        .sorted(Comparator.comparing((DocumentReader.Located i) -> -i.box().getT()))
                        .toList();
        assertEquals(List.of("L1", "R1", "L2", "R2"), texts(byHeight));
    }

    @Test
    void skipsFurnitureAndTextInsidePicturesButKeepsCaptions() {
        var doc = JSON.readValue("""
                {"schema_name":"DoclingDocument","version":"1.0.0","name":"figure",
                 "body":{"self_ref":"#/body","label":"unspecified","name":"_root_","children":[
                   {"$ref":"#/texts/0"},{"$ref":"#/pictures/0"}]},
                 "pictures":[{"self_ref":"#/pictures/0","label":"picture","content_layer":"body","prov":[],
                   "children":[{"$ref":"#/texts/1"},{"$ref":"#/texts/2"}],"captions":[{"$ref":"#/texts/1"}]}],
                 "texts":[%s,%s,%s]}""".formatted(
                        text(0, "header", 50, 780).replace("{\"self_ref\"", "{\"content_layer\":\"furniture\",\"self_ref\""),
                        text(1, "caption", 50, 400),
                        text(2, "axis label", 50, 500)),
                DoclingDocument.class);

        assertEquals(List.of("", "caption"), texts(DocumentReader.readingOrder(doc)));
    }

    /** Output of the real Docling, from its own test suite (MIT): page 9 of arXiv 2305.03393. */
    @Test
    void readsRealDoclingOutput() throws Exception {
        DoclingDocument doc;
        try (var in = getClass().getResourceAsStream("/docling-real-page.json")) {
            doc = JSON.readValue(in, DoclingDocument.class);
        }
        var items = DocumentReader.readingOrder(doc);
        assertTrue(items.stream().allMatch(i -> i.page() != null && i.box() != null));

        var rows = DocumentReader.rows(doc.getTables().getFirst());
        rows.forEach(System.out::println);
        // "TEDs" is one header cell over three columns.
        assertTrue(rows.getFirst().contains("TEDs | TEDs | TEDs"), rows.getFirst());
    }

    static List<String> texts(List<DocumentReader.Located> items) {
        return items.stream().map(DocumentReader.Located::text).toList();
    }

    static String text(int n, String text, int left, int top) {
        return """
                {"self_ref":"#/texts/%d","parent":{"$ref":"#/body"},"children":[],"label":"text","orig":"%s","text":"%s",
                 "prov":[{"page_no":1,"charspan":[0,2],
                  "bbox":{"l":%d,"t":%d,"r":%d,"b":%d,"coord_origin":"BOTTOMLEFT"}}]}"""
                .formatted(n, text, text, left, top, left + 200, top - 20);
    }
}
