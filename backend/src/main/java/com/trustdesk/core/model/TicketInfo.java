package com.trustdesk.core.model;

import java.time.OffsetDateTime;

/** The original customer message is kept verbatim for auditability; it is untrusted input. */
public record TicketInfo(String ticketId, String customerId, String orderId, String channel, String subject,
                         String body, OffsetDateTime createdAt, String status) {
}
