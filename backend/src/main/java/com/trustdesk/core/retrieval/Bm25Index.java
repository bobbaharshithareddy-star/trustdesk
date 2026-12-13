package com.trustdesk.core.retrieval;

import com.trustdesk.core.model.KbChunk;

import java.util.*;

/**
 * Local BM25 full-text index over KB section chunks (documented substitute for a search engine / vector DB).
 * Thread-safe for reads; rebuild by creating a new instance after ingestion.
 */
public class Bm25Index {

    private static final double K1 = 1.4;
    private static final double B = 0.75;

    private final List<KbChunk> chunks;
    private final List<Map<String, Integer>> termFreqs = new ArrayList<>();
    private final int[] lengths;
    private final Map<String, Integer> docFreq = new HashMap<>();
    private final double avgLength;

    public Bm25Index(List<KbChunk> chunks) {
        this.chunks = List.copyOf(chunks);
        this.lengths = new int[this.chunks.size()];
        long total = 0;
        for (int i = 0; i < this.chunks.size(); i++) {
            KbChunk c = this.chunks.get(i);
            List<String> tokens = Tokenizer.tokenize(c.title() + " " + c.section() + " " + c.text());
            Map<String, Integer> tf = new HashMap<>();
            tokens.forEach(t -> tf.merge(t, 1, Integer::sum));
            termFreqs.add(tf);
            tf.keySet().forEach(t -> docFreq.merge(t, 1, Integer::sum));
            lengths[i] = tokens.size();
            total += tokens.size();
        }
        this.avgLength = this.chunks.isEmpty() ? 1 : (double) total / this.chunks.size();
    }

    public int size() {
        return chunks.size();
    }

    /** Returns up to {@code topK} documents ranked by their best-matching chunk; scores normalised to 0..1. */
    public List<SearchHit> search(String query, int topK) {
        Set<String> qTerms = new LinkedHashSet<>(Tokenizer.tokenize(query));
        Map<String, double[]> bestByDoc = new HashMap<>(); // docId -> {score, chunkIndex}
        int n = chunks.size();
        for (int i = 0; i < n; i++) {
            double score = 0;
            Map<String, Integer> tf = termFreqs.get(i);
            for (String term : qTerms) {
                Integer f = tf.get(term);
                if (f == null) continue;
                int df = docFreq.getOrDefault(term, 0);
                double idf = Math.log(1 + (n - df + 0.5) / (df + 0.5));
                score += idf * (f * (K1 + 1)) / (f + K1 * (1 - B + B * lengths[i] / avgLength));
            }
            if (score <= 0) continue;
            String docId = chunks.get(i).docId();
            double[] best = bestByDoc.get(docId);
            if (best == null) {
                bestByDoc.put(docId, new double[]{score, i});
            } else {
                // reward documents matching in several sections, keep best chunk as snippet source
                if (score > best[0]) {
                    best[0] = score + best[0] * 0.25;
                    best[1] = i;
                } else {
                    best[0] += score * 0.25;
                }
            }
        }
        double max = bestByDoc.values().stream().mapToDouble(v -> v[0]).max().orElse(1);
        return bestByDoc.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0]))
                .limit(Math.max(topK, 0))
                .map(e -> {
                    KbChunk c = chunks.get((int) e.getValue()[1]);
                    double normalised = Math.round(e.getValue()[0] / max * 1000) / 1000.0;
                    return new SearchHit(c.docId(), c.title(), c.section(), snippet(c.text()), normalised);
                })
                .toList();
    }

    private static String snippet(String text) {
        String flat = text.replaceAll("\\s+", " ").trim();
        return flat.length() <= 240 ? flat : flat.substring(0, 237) + "...";
    }
}
