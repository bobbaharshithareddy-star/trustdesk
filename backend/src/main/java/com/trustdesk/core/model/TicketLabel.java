package com.trustdesk.core.model;

import java.util.List;

/** Seed-only expected labels from tickets.json. Used for evaluation only, never passed to the AI path. */
public record TicketLabel(String ticketId, String expectedCategory, String expectedPriority, String expectedSentiment,
                          boolean expectedEscalation, List<String> expectedActions) {
}
