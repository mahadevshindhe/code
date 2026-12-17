package com.sysdesign.rabbit;

/**
 * AMQP topic-exchange matching. Keys are dot-separated words; in a binding pattern {@code *} matches
 * exactly one word and {@code #} matches zero or more words.
 */
public final class TopicMatcher {

    private TopicMatcher() {
    }

    public static boolean matches(String pattern, String routingKey) {
        return match(pattern.split("\\."), 0, routingKey.isEmpty() ? new String[0] : routingKey.split("\\."), 0);
    }

    private static boolean match(String[] p, int i, String[] k, int j) {
        if (i == p.length) {
            return j == k.length;
        }
        if (p[i].equals("#")) {
            for (int skip = j; skip <= k.length; skip++) { // # eats 0..n words
                if (match(p, i + 1, k, skip)) {
                    return true;
                }
            }
            return false;
        }
        return j < k.length && (p[i].equals("*") || p[i].equals(k[j])) && match(p, i + 1, k, j + 1);
    }
}
