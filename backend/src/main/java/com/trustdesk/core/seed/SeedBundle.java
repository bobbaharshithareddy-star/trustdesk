package com.trustdesk.core.seed;

import com.trustdesk.core.model.*;

import java.util.List;

public record SeedBundle(List<CustomerInfo> customers, List<OrderInfo> orders, List<TicketInfo> tickets,
                         List<TicketLabel> ticketLabels, List<ToolSpec> tools, List<EvalCase> evalCases,
                         List<KbDocument> documents) {
}
