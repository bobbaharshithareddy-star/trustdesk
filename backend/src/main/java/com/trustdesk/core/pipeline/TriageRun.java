package com.trustdesk.core.pipeline;

import com.trustdesk.core.ai.TriageOutput;
import com.trustdesk.core.guardrail.GuardrailReport;
import com.trustdesk.core.policy.EscalationDecision;
import com.trustdesk.core.retrieval.SearchHit;

import java.util.List;

public record TriageRun(TriageOutput output, EscalationDecision escalation, GuardrailReport guardrails,
                        List<SearchHit> retrieved, List<String> blockedDocIds, String provider, String model,
                        long latencyMs) {
}
