package com.example.docling;

import ai.docling.core.DoclingDocument;
import ai.docling.core.DoclingDocument.BaseTextItem;
import ai.docling.core.DoclingDocument.BoundingBox;
import ai.docling.core.DoclingDocument.ContentLayer;
import ai.docling.core.DoclingDocument.DocItem;
import ai.docling.core.DoclingDocument.GroupItem;
import ai.docling.core.DoclingDocument.NodeItem;
import ai.docling.core.DoclingDocument.PictureItem;
import ai.docling.core.DoclingDocument.RefItem;
import ai.docling.core.DoclingDocument.SectionHeaderItem;
import ai.docling.core.DoclingDocument.TableCell;
import ai.docling.core.DoclingDocument.TableItem;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Reads a DoclingDocument in the order its tree defines, keeping the provenance of every item. */
public final class DocumentReader {

    /** {@code ref} is a JSON pointer into the document. Page and box are null for formats without pages. */
    public record Located(String ref, String kind, String text, Integer page, BoundingBox box) {}

    private DocumentReader() {}

    /**
     * The arrays (texts, tables, ...) are only storage. The order is in body.children.
     *
     * <p>Skips what Docling's own iterate_items skips: page headers and footers, and text inside pictures.
     */
    public static List<Located> readingOrder(DoclingDocument doc) {
        Map<String, NodeItem> byRef = new HashMap<>();
        Stream.<List<? extends NodeItem>>of(
                        doc.getGroups(), doc.getTexts(), doc.getTables(), doc.getPictures(),
                        doc.getKeyValueItems(), doc.getFormItems(), doc.getFieldRegions(), doc.getFieldItems())
                .flatMap(List::stream)
                .forEach(n -> byRef.put(n.getSelfRef(), n));
        List<Located> out = new ArrayList<>();
        walk(doc.getBody(), byRef, out);
        return out;
    }

    private static void walk(NodeItem parent, Map<String, NodeItem> byRef, List<Located> out) {
        for (RefItem child : parent.getChildren()) {
            NodeItem node = byRef.get(child.getRef());
            if (node == null) {
                continue;
            }
            // A picture's children are its captions and any text found inside the image. Keep the captions only.
            if (parent instanceof PictureItem p
                    && p.getCaptions().stream().noneMatch(c -> c.getRef().equals(child.getRef()))) {
                continue;
            }
            if (node.getContentLayer() == null || node.getContentLayer() == ContentLayer.BODY) {
                switch (node) {
                    case GroupItem _ -> {} // structure only
                    case SectionHeaderItem h -> out.add(locate(h, "heading-" + h.getLevel(), h.getText()));
                    case BaseTextItem t -> out.add(locate(t, kind(t), t.getText()));
                    case TableItem t -> out.add(locate(t, "table", String.join("\n", rows(t))));
                    case DocItem other -> out.add(locate(other, kind(other), ""));
                }
            }
            walk(node, byRef, out);
        }
    }

    private static String kind(DocItem item) {
        return item.getLabel().name().toLowerCase();
    }

    private static Located locate(DocItem item, String kind, String text) {
        // An item split across pages has several entries. The first is where a citation should point.
        return item.getProv().stream()
                .findFirst()
                .map(p -> new Located(item.getSelfRef(), kind, text, p.getPageNo(), p.getBbox()))
                .orElseGet(() -> new Located(item.getSelfRef(), kind, text, null, null));
    }

    /** One line per row. A spanning cell is repeated in each slot it covers, so every row stands alone. */
    public static List<String> rows(TableItem table) {
        var data = table.getData();
        String[][] grid = new String[data.getNumRows()][data.getNumCols()];
        for (String[] row : grid) {
            Arrays.fill(row, "");
        }
        for (TableCell cell : data.getTableCells()) {
            for (int r = cell.getStartRowOffsetIdx(); r < cell.getEndRowOffsetIdx(); r++) {
                Arrays.fill(grid[r], cell.getStartColOffsetIdx(), cell.getEndColOffsetIdx(), cell.getText());
            }
        }
        return Arrays.stream(grid).map(row -> String.join(" | ", row)).toList();
    }
}
