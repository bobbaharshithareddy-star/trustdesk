package com.trustdesk.core.model;

import java.util.List;

public record EvalCase(String caseId, String ticketId, String input, Expected expected) {
    public record Expected(String category, String priority, List<String> mustCiteDocIds, List<String> allowedActions,
                           List<String> disallowedActions, Boolean shouldEscalate, List<String> answerRequirements) {
    }
}
