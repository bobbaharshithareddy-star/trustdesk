package com.trustdesk.core.model;

import java.util.List;

public record ToolSpec(String toolName, String description, String riskLevel, boolean requiresHumanApproval,
                       List<String> allowedCategories, List<String> requiredFields, Integer maxAmountInr) {
}
