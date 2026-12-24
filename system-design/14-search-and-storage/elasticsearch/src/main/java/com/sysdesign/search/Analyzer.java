package com.sysdesign.search;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns text into index terms: tokenize, lowercase, drop stop words, stem. The same chain must run at
 * index time and at query time, otherwise the query's terms never meet the document's terms.
 */
public final class Analyzer {

    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> STOP_WORDS = Set.of("a", "an", "and", "for", "in", "of", "or", "the", "to", "with");

    private Analyzer() {
    }

    public static List<String> analyze(String text) {
        return NON_WORD.splitAsStream(text.toLowerCase(Locale.ROOT))
                .filter(t -> !t.isEmpty() && !STOP_WORDS.contains(t))
                .map(Analyzer::stem)
                .toList();
    }

    /** shortcut: strips English plurals only; use Lucene's Porter/Snowball stemmers for real text. */
    private static String stem(String term) {
        if (term.length() > 4 && term.endsWith("ies")) {
            return term.substring(0, term.length() - 3) + "y";
        }
        boolean plural = term.length() > 3 && term.endsWith("s") && !term.endsWith("ss");
        return plural ? term.substring(0, term.length() - 1) : term;
    }
}
