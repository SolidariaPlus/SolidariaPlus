package com.solidariaplus.membership.membermanagement.domain.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Jaro-Winkler similarity of two names after removing accents, case, punctuation and word order, so
 * that "Pérez Juan" and "JUAN PEREZ" are equal.
 */
public final class NameSimilarity {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}]+");
    private static final double PREFIX_WEIGHT = 0.1;
    private static final int PREFIX_LIMIT = 4;

    private NameSimilarity() {}

    /** From 0 (nothing in common) to 1 (the same name). */
    public static double of(String first, String second) {
        String left = normalize(first);
        String right = normalize(second);
        if (left.isEmpty() || right.isEmpty()) {
            return 0;
        }
        double jaro = jaro(left, right);
        int prefix = 0;
        int limit = Math.min(PREFIX_LIMIT, Math.min(left.length(), right.length()));
        while (prefix < limit && left.charAt(prefix) == right.charAt(prefix)) {
            prefix++;
        }
        return jaro + prefix * PREFIX_WEIGHT * (1 - jaro);
    }

    static String normalize(String name) {
        String plain = DIACRITICS
                .matcher(Normalizer.normalize(name, Normalizer.Form.NFD))
                .replaceAll("");
        return Arrays.stream(SEPARATORS.split(plain.toUpperCase(Locale.ROOT)))
                .filter(word -> !word.isEmpty())
                .sorted()
                .collect(Collectors.joining(" "));
    }

    private static double jaro(String left, String right) {
        boolean[] leftMatched = new boolean[left.length()];
        boolean[] rightMatched = new boolean[right.length()];
        int matches = match(left, right, leftMatched, rightMatched);
        if (matches == 0) {
            return 0;
        }
        double transposed = transpositions(left, right, leftMatched, rightMatched) / 2.0;
        return ((double) matches / left.length() + (double) matches / right.length() + (matches - transposed) / matches)
                / 3;
    }

    private static int match(String left, String right, boolean[] leftMatched, boolean[] rightMatched) {
        int window = Math.max(0, Math.max(left.length(), right.length()) / 2 - 1);
        int matches = 0;
        for (int i = 0; i < left.length(); i++) {
            int end = Math.min(right.length(), i + window + 1);
            for (int j = Math.max(0, i - window); j < end; j++) {
                if (!rightMatched[j] && left.charAt(i) == right.charAt(j)) {
                    leftMatched[i] = true;
                    rightMatched[j] = true;
                    matches++;
                    break;
                }
            }
        }
        return matches;
    }

    private static int transpositions(String left, String right, boolean[] leftMatched, boolean[] rightMatched) {
        int count = 0;
        int j = 0;
        for (int i = 0; i < left.length(); i++) {
            if (!leftMatched[i]) {
                continue;
            }
            while (!rightMatched[j]) {
                j++;
            }
            if (left.charAt(i) != right.charAt(j)) {
                count++;
            }
            j++;
        }
        return count;
    }
}
