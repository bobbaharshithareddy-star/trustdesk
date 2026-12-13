package com.trustdesk.core.ai;

import com.trustdesk.core.guardrail.GuardrailFlag;

import java.util.Set;

/**
 * What the model sees for triage. Seed "expected_*" labels are never part of this input.
 *
 * @param withinReturnWindow     evaluated against the ticket's created_at
 * @param hasNonReturnableItem   order contains software / final-sale items
 */
public record TriageInput(String subject, String body, Set<GuardrailFlag> guardrailFlags, boolean hasOrder,
                          String orderStatus, boolean withinReturnWindow, boolean hasNonReturnableItem,
                          String customerTier) {
}
