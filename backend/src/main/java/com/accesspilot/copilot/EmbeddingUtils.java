package com.accesspilot.copilot;

import java.util.*;

/**
 * Lightweight, zero-cost, deterministic 128-dimensional local embedding generator.
 * Produces normalized vectors suitable for cosine similarity in H2 dev mode AND
 * pgvector vector(128) in production without requiring external paid embedding APIs.
 * Can be swapped transparently for Spring AI EmbeddingModel (Ollama / OpenAI).
 */
public final class EmbeddingUtils {
    public static final int DIMENSIONS = 128;
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
            "have", "has", "had", "not", "but", "can", "will", "shall", "must", "may",
            "all", "any", "into", "over", "under", "more", "than", "also", "such", "their",
            "they", "them", "its", "our", "your", "when", "where", "which", "who", "what"
    );

    private EmbeddingUtils() {}

    public static List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return List.of();
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", " ");
        List<String> tokens = new ArrayList<>();
        for (String t : cleaned.split("\\s+")) {
            if (t.length() >= 3 && !STOP_WORDS.contains(t)) {
                tokens.add(t);
            }
        }
        return tokens;
    }

    public static double[] embed(String text) {
        double[] vec = new double[DIMENSIONS];
        List<String> tokens = tokenize(text);
        if (tokens.isEmpty()) return vec;
        for (int i = 0; i < tokens.size(); i++) {
            String tok = tokens.get(i);
            addFeature(vec, tok, 1.0);
            if (tok.length() >= 5) {
                addFeature(vec, tok.substring(0, 5), 0.4); // simple stem boost
            }
            if (i + 1 < tokens.size()) {
                addFeature(vec, tok + "_" + tokens.get(i + 1), 0.65); // bigram
            }
        }
        double norm = 0.0;
        for (double v : vec) norm += v * v;
        if (norm > 0) {
            double inv = 1.0 / Math.sqrt(norm);
            for (int i = 0; i < DIMENSIONS; i++) vec[i] *= inv;
        }
        return vec;
    }

    private static void addFeature(double[] vec, String feature, double weight) {
        int h = feature.hashCode();
        int idx = Math.floorMod(h, DIMENSIONS);
        double sign = ((h >>> 31) == 0) ? 1.0 : -1.0;
        vec[idx] += sign * weight;
    }

    public static String toJson(double[] vec) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vec.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.ROOT, "%.5f", vec[i]));
        }
        sb.append(']');
        return sb.toString();
    }

    public static double[] fromJson(String json) {
        double[] vec = new double[DIMENSIONS];
        if (json == null || json.length() < 3) return vec;
        String inner = json.trim();
        if (inner.startsWith("[")) inner = inner.substring(1);
        if (inner.endsWith("]")) inner = inner.substring(0, inner.length() - 1);
        if (inner.isBlank()) return vec;
        String[] parts = inner.split(",");
        for (int i = 0; i < Math.min(parts.length, DIMENSIONS); i++) {
            try {
                vec[i] = Double.parseDouble(parts[i].trim());
            } catch (NumberFormatException ignored) {}
        }
        return vec;
    }

    public static double cosine(double[] a, double[] b) {
        double dot = 0.0;
        int len = Math.min(a.length, b.length);
        for (int i = 0; i < len; i++) dot += a[i] * b[i];
        return Math.max(0.0, Math.min(1.0, dot));
    }
}
