package com.narayam.pooja;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Counter search over English name, Malayalam name and aliases. Plain string comparison,
 * no regular expressions built from user input.
 */
public final class PoojaSearch {

    private static final int MAX_QUERY = 64;
    private static final int MAX_TEXT = 128;
    private static final int NO_MATCH = Integer.MAX_VALUE;

    private PoojaSearch() {
    }

    /**
     * Matching items, best first; equal matches keep their incoming order. A blank query
     * returns every item. {@code texts} gives the searchable strings of an item.
     */
    public static <T> List<T> search(List<T> items, String query, Function<T, List<String>> texts) {
        int[] q = limit(normalize(query), MAX_QUERY);
        if (q.length == 0) {
            return items;
        }
        record Hit<T>(T item, int score) {
        }
        return items.stream()
                .map(item -> new Hit<>(item, texts.apply(item).stream()
                        .mapToInt(text -> score(q, normalize(text)))
                        .min().orElse(NO_MATCH)))
                .filter(hit -> hit.score() != NO_MATCH)
                .sorted(Comparator.comparingInt(Hit<T>::score))
                .map(Hit::item)
                .toList();
    }

    /** NFC, lower case, single spaces; old-style chillu letters become the atomic ones. */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .replace("\u0D23\u0D4D\u200D", "\u0D7A")
                .replace("\u0D28\u0D4D\u200D", "\u0D7B")
                .replace("\u0D30\u0D4D\u200D", "\u0D7C")
                .replace("\u0D32\u0D4D\u200D", "\u0D7D")
                .replace("\u0D33\u0D4D\u200D", "\u0D7E")
                .replace("\u0D15\u0D4D\u200D", "\u0D7F")
                .replace("\u200C", "")
                .replace("\u200D", "")
                .toLowerCase(Locale.ROOT)
                .strip()
                .replaceAll("\\s+", " ");
    }

    /** 0 exact, 1 starts with, 2 a word starts with, 3 contains, 4 and up typo matches. */
    private static int score(int[] q, String text) {
        String query = new String(q, 0, q.length);
        if (text.equals(query)) {
            return 0;
        }
        if (text.startsWith(query)) {
            return 1;
        }
        if (text.contains(" " + query)) {
            return 2;
        }
        // One or two characters match only the start of a word
        if (q.length <= 2) {
            return NO_MATCH;
        }
        if (text.contains(query)) {
            return 3;
        }
        int allowed = q.length >= 8 ? 2 : q.length >= 4 ? 1 : 0;
        if (allowed == 0) {
            return NO_MATCH;
        }
        int best = prefixDistance(q, limit(text, MAX_TEXT));
        for (String word : text.split(" ")) {
            best = Math.min(best, prefixDistance(q, limit(word, MAX_TEXT)));
        }
        return best <= allowed ? 3 + best : NO_MATCH;
    }

    private static int[] limit(String value, int max) {
        return value.codePoints().limit(max).toArray();
    }

    /** Smallest edit distance between the query and any beginning of the text. */
    private static int prefixDistance(int[] q, int[] text) {
        int[] previous = new int[text.length + 1];
        int[] current = new int[text.length + 1];
        for (int j = 0; j <= text.length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= q.length; i++) {
            current[0] = i;
            for (int j = 1; j <= text.length; j++) {
                int substitute = previous[j - 1] + (q[i - 1] == text[j - 1] ? 0 : 1);
                current[j] = Math.min(substitute, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        int best = previous[0];
        for (int value : previous) {
            best = Math.min(best, value);
        }
        return best;
    }
}
