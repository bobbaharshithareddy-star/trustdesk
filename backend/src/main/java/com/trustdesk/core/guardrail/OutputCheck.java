package com.trustdesk.core.guardrail;

import java.util.List;

/**
 * @param body       sanitised draft body
 * @param citations  citation ids that survived validation (subset of allowed doc ids)
 * @param findings   what was removed / redacted
 * @param unsafe     true when the text contained an unsafe promise or secret; callers should fall back
 */
public record OutputCheck(String body, List<String> citations, List<GuardrailFinding> findings, boolean unsafe) {
}
