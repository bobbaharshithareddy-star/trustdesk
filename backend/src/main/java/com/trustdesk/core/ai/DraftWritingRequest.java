package com.trustdesk.core.ai;

import com.trustdesk.core.policy.PolicySegment;

import java.util.List;

/**
 * Input for the "writer" step. Deliberately contains only policy-approved statements, never the raw
 * customer message, so injected instructions cannot reach the writer model.
 *
 * @param deterministicDraft reference draft built from the same segments (used by the deterministic provider
 *                           and as a safe fallback)
 */
public record DraftWritingRequest(String customerFirstName, List<PolicySegment> segments, String deterministicDraft) {
}
