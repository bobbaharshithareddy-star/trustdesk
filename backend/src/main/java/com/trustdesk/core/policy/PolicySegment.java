package com.trustdesk.core.policy;

/**
 * One approved statement for the draft.
 *
 * @param docId    the KB document that supports the statement (null for courtesy text)
 * @param optional when true, the statement is silently dropped if the doc was not retrieved; otherwise a missing
 *                 doc means the claim is unsupported and the ticket is escalated
 */
public record PolicySegment(String docId, String text, boolean optional) {
    public static PolicySegment of(String docId, String text) {
        return new PolicySegment(docId, text, false);
    }

    public static PolicySegment optional(String docId, String text) {
        return new PolicySegment(docId, text, true);
    }

    public static PolicySegment plain(String text) {
        return new PolicySegment(null, text, true);
    }
}
