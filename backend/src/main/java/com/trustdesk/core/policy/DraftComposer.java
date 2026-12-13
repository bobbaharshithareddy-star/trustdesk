package com.trustdesk.core.policy;

import java.util.List;

/** Builds the deterministic reply text: greeting, one paragraph per approved segment with its [KB-...] tag, sign-off. */
public final class DraftComposer {

    private DraftComposer() {
    }

    public static String compose(String firstName, List<PolicySegment> segments) {
        StringBuilder sb = new StringBuilder("Hi ").append(firstName).append(",\n\n");
        for (PolicySegment s : segments) {
            sb.append(s.text());
            if (s.docId() != null) sb.append(" [").append(s.docId()).append("]");
            sb.append("\n\n");
        }
        sb.append("Best regards,\nTrustDesk Support");
        return sb.toString();
    }
}
