package com.trustdesk.core.policy;

import java.util.Map;

public record RecommendedAction(String toolName, Map<String, Object> payload, boolean requiresHumanApproval,
                                String riskLevel, String reason) {
}
