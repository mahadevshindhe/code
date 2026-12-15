package com.sysdesign.indexing;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * A composite index on (country, city), modeled as its sorted leaf level: entries "country|city|rowId".
 * Sorting by country first is what makes the leftmost-prefix rule true: a predicate on country, or on
 * country and city, is one contiguous range; a predicate on city alone is scattered across the index.
 */
public final class CompositeIndex {

    public record Row(int id, String country, String city) {
    }

    private final TreeSet<String> entries = new TreeSet<>();

    public long entriesExamined;

    public void add(Row r) {
        entries.add(r.country() + "|" + r.city() + "|" + r.id());
    }

    /** WHERE country = ?: a range on the first column. */
    public List<Integer> byCountry(String country) {
        return prefix(country + "|");
    }

    /** WHERE country = ? AND city = ?: a narrower range on both columns. */
    public List<Integer> byCountryAndCity(String country, String city) {
        return prefix(country + "|" + city + "|");
    }

    /** WHERE city = ?: no leading column, so every entry is read (a full index scan at best). */
    public List<Integer> byCity(String city) {
        List<Integer> out = new ArrayList<>();
        for (String e : entries) {
            entriesExamined++;
            String[] parts = e.split("\\|");
            if (parts[1].equals(city)) {
                out.add(Integer.parseInt(parts[2]));
            }
        }
        return out;
    }

    private List<Integer> prefix(String p) {
        List<Integer> out = new ArrayList<>();
        for (String e : entries.subSet(p, true, p + Character.MAX_VALUE, true)) {
            entriesExamined++;
            out.add(Integer.parseInt(e.substring(e.lastIndexOf('|') + 1)));
        }
        return out;
    }
}
