package com.trustdesk.core.model;

import java.time.LocalDate;

/**
 * Ticket plus linked customer/order. All policy windows are evaluated relative to
 * {@link #ticketDate()} (the ticket's created_at), never the wall clock.
 */
public record TicketContext(TicketInfo ticket, CustomerInfo customer, OrderInfo order) {

    public LocalDate ticketDate() {
        return ticket.createdAt().toLocalDate();
    }

    public String fullText() {
        return (ticket.subject() == null ? "" : ticket.subject()) + "\n" + (ticket.body() == null ? "" : ticket.body());
    }

    /** True when the order was delivered and the ticket was created on/before eligible_return_until. */
    public boolean withinReturnWindow() {
        if (order == null || order.eligibleReturnUntil() == null) return false;
        return !ticketDate().isAfter(order.eligibleReturnUntil());
    }

    public boolean isGoldCustomer() {
        return customer != null && customer.isGold();
    }
}
