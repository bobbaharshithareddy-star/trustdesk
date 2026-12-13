package com.trustdesk.core.policy;

import java.util.List;

public record PolicyDecision(List<PolicySegment> segments, List<RecommendedAction> recommendedActions,
                             List<BlockedAction> blockedActions, EscalationDecision escalation, List<String> notes) {
}
