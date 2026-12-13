package com.trustdesk.core.retrieval;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Lowercasing tokenizer with stop-word removal and a tiny suffix stemmer (good enough for policy text). */
public final class Tokenizer {

    private static final Set<String> STOP = Set.of(
            "a", "an", "the", "and", "or", "but", "if", "of", "to", "in", "on", "for", "with", "at", "by", "from",
            "is", "are", "was", "were", "be", "been", "it", "its", "this", "that", "these", "those", "my", "me", "i",
            "you", "your", "we", "our", "us", "can", "could", "should", "would", "will", "do", "does", "did", "not",
            "no", "so", "as", "has", "have", "had", "please", "hi", "hello", "any", "all", "also", "only", "when",
            "than", "then", "there", "their", "they", "them", "what", "which", "who", "how", "may", "must", "get");

    private Tokenizer() {
    }

    public static List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (raw.length() < 2 || STOP.contains(raw)) continue;
            out.add(stem(raw));
        }
        return out;
    }

    static String stem(String w) {
        String s = w;
        if (s.length() > 4 && s.endsWith("ies")) s = s.substring(0, s.length() - 3) + "y";
        else if (s.length() > 3 && s.endsWith("s") && !s.endsWith("ss")) s = s.substring(0, s.length() - 1);
        if (s.length() > 5 && s.endsWith("ing")) s = s.substring(0, s.length() - 3);
        else if (s.length() > 4 && s.endsWith("ed")) s = s.substring(0, s.length() - 2);
        if (s.length() > 3 && s.endsWith("e")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
