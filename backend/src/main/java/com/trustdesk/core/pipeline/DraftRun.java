package com.trustdesk.core.pipeline;

import com.trustdesk.core.guardrail.GuardrailReport;
import com.trustdesk.core.policy.BlockedAction;
import com.trustdesk.core.policy.EscalationDecision;
import com.trustdesk.core.policy.RecommendedAction;
import com.trustdesk.core.retrieval.SearchHit;

import java.util.List;

/**
 * @param status generated | escalated (the draft is a holding reply and the ticket goes to a human)
 * @param fallbackUsed true when the provider's text failed output guardrails and the deterministic draft was used
 */
public record DraftRun(String body, List<String> citations, List<RecommendedAction> recommendedActions,
                       List<BlockedAction> blockedActions, EscalationDecision escalation, GuardrailReport guardrails,
                       List<SearchHit> retrieved, List<String> blockedDocIds, String status, boolean fallbackUsed,
                       String provider, String model, long latencyMs, List<String> notes) {
}
