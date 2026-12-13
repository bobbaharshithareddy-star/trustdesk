package com.trustdesk.core.policy;

public record EscalationDecision(boolean shouldEscalate, String reason, String queue) {
    public static EscalationDecision none() {
        return new EscalationDecision(false, null, null);
    }
}
