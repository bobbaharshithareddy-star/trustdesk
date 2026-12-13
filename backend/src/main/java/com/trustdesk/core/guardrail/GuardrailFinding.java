package com.trustdesk.core.guardrail;

/**
 * @param source where the issue was found: "customer_message", a doc id, "draft_output", "tool_policy"
 */
public record GuardrailFinding(GuardrailFlag flag, String evidence, String source) {
}
