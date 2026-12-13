package com.trustdesk.core.eval;

import java.util.List;

/** What the system produced for one eval case (from a real triage + draft run). */
public record CaseOutcome(String predictedCategory, String predictedPriority, List<String> citations,
                          List<String> recommendedActions, List<String> blockedActions, boolean escalated,
                          String draftBody, List<String> guardrailFlags, String triageRunId, String draftRunId) {
}
