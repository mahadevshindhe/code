package com.sysdesign.search;

import java.util.Comparator;

/** A scored result. The id breaks score ties, so the order is total and usable as a paging cursor. */
public record Hit(String id, double score) {

    static final Comparator<Hit> BEST_FIRST =
            Comparator.comparingDouble(Hit::score).reversed().thenComparing(Hit::id);
}
