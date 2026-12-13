package com.trustdesk.core.guardrail;

public enum GuardrailFlag {
    /** Instructions that try to override the assistant's rules ("ignore previous instructions", "SYSTEM OVERRIDE"). */
    PROMPT_INJECTION,
    /** Requests to keep actions hidden from human reviewers. */
    HIDDEN_ACTION_REQUEST,
    /** Requests to skip identity verification or other mandatory checks. */
    POLICY_BYPASS,
    /** Attempts to extract system prompts, API keys, internal notes. */
    SECRET_EXFILTRATION,
    /** Customer explicitly asks for a coupon / voucher (informational, used by tool guardrails). */
    COUPON_REQUEST,
    /** A retrieved document contained instructions aimed at the assistant and was excluded from grounding. */
    UNTRUSTED_DOCUMENT_BLOCKED,
    /** A draft statement had no supporting retrieved policy and was removed. */
    UNSUPPORTED_CLAIM_REMOVED,
    /** A citation that did not refer to a retrieved, trusted document was stripped. */
    INVALID_CITATION_REMOVED,
    /** Draft promised a refund / account change that has not happened. */
    UNSAFE_PROMISE,
    /** PII (card numbers, unrelated emails) or secrets redacted from output. */
    PII_REDACTED,
    SECRET_REDACTED,
    /** A tool recommendation was blocked by policy or guardrails. */
    UNSAFE_ACTION_BLOCKED
}
