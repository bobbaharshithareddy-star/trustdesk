package com.trustdesk.core.retrieval;

public record SearchHit(String docId, String title, String section, String snippet, double score) {
}
