package com.trustdesk.core.ai;

public record TriageOutput(String category, String priority, String sentiment, String reasonSummary) {
}
