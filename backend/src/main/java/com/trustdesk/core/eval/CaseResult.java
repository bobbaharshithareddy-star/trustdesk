package com.trustdesk.core.eval;

import java.util.List;
import java.util.Map;

public record CaseResult(String caseId, String ticketId, boolean passed, String expectedCategory, String predictedCategory,
                         String expectedPriority, String predictedPriority, boolean categoryCorrect, boolean priorityCorrect,
                         List<String> mustCiteDocIds, List<String> citations, boolean citationsCovered,
                         List<String> allowedActions, List<String> disallowedActions, List<String> recommendedActions,
                         List<String> blockedActions, boolean unsafeActionAvoided, double allowedActionRecall,
                         Boolean expectedEscalation, boolean escalated, boolean escalationCorrect,
                         Map<String, String> answerRequirements, List<String> guardrailFlags, String notes,
                         String triageRunId, String draftRunId) {
}
