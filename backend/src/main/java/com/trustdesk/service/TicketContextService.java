package com.trustdesk.service;

import com.trustdesk.common.ApiException;
import com.trustdesk.core.model.TicketContext;
import com.trustdesk.domain.TicketEntity;
import com.trustdesk.repo.CustomerRepository;
import com.trustdesk.repo.OrderRepository;
import com.trustdesk.repo.TicketRepository;
import org.springframework.stereotype.Service;

@Service
public class TicketContextService {

    private final TicketRepository tickets;
    private final CustomerRepository customers;
    private final OrderRepository orders;

    public TicketContextService(TicketRepository tickets, CustomerRepository customers, OrderRepository orders) {
        this.tickets = tickets;
        this.customers = customers;
        this.orders = orders;
    }


    public TicketEntity ticket(String ticketId) {
        return tickets.findById(ticketId).orElseThrow(() -> ApiException.notFound("Ticket", ticketId));
    }

    public TicketContext context(String ticketId) {
        TicketEntity t = ticket(ticketId);
        return new TicketContext(Mappers.toCore(t),
                t.getCustomerId() == null ? null : customers.findById(t.getCustomerId()).map(Mappers::toCore).orElse(null),
                t.getOrderId() == null ? null : orders.findById(t.getOrderId()).map(Mappers::toCore).orElse(null));
    }
}
