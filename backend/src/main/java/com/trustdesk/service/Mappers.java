package com.trustdesk.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.trustdesk.common.Json;
import com.trustdesk.core.model.*;
import com.trustdesk.domain.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Entity <-> core model mapping. The core never sees seed eval labels. */
public final class Mappers {

    private Mappers() {
    }

    public static CustomerInfo toCore(CustomerEntity c) {
        if (c == null) return null;
        return new CustomerInfo(c.getCustomerId(), c.getName(), c.getEmail(), c.getTier(), c.getCountry(), c.getCreatedAt(), c.isVerified(), c.getTags());
    }

    public static OrderInfo toCore(OrderEntity o) {
        if (o == null) return null;
        return new OrderInfo(o.getOrderId(), o.getCustomerId(), o.getStatus(), o.getPlacedAt(), o.getDeliveredAt(),
                o.getEligibleReturnUntil(), o.getTotal(), o.getCurrency(), o.getPaymentStatus(), o.getTrackingNumber(), items(o));
    }

    public static List<OrderItemInfo> items(OrderEntity o) {
        List<Map<String, Object>> raw = Json.read(o.getItemsJson(), new TypeReference<List<Map<String, Object>>>() {}, List.of());
        List<OrderItemInfo> out = new ArrayList<>();
        for (Map<String, Object> m : raw) {
            out.add(new OrderItemInfo((String) m.get("sku"), (String) m.get("name"),
                    m.get("quantity") == null ? 1 : ((Number) m.get("quantity")).intValue(),
                    (String) m.get("category"), Boolean.TRUE.equals(m.get("final_sale"))));
        }
        return out;
    }

    public static TicketInfo toCore(TicketEntity t) {
        return new TicketInfo(t.getTicketId(), t.getCustomerId(), t.getOrderId(), t.getChannel(), t.getSubject(), t.getBody(),
                t.getCreatedAt(), t.getStatus());
    }

    public static KbDocument toCore(KnowledgeDocumentEntity d) {
        return new KbDocument(d.getDocId(), d.getTitle(), d.getContent(), d.getSourcePath(), d.getVersion(), d.getAudience());
    }

    public static ToolSpec toCore(ToolDefinitionEntity t) {
        return new ToolSpec(t.getToolName(), t.getDescription(), t.getRiskLevel(), t.isRequiresHumanApproval(),
                t.getAllowedCategories(), t.getRequiredFields(), t.getMaxAmountInr());
    }

    public static EvalCase toCore(EvalCaseEntity e) {
        Map<String, Object> x = Json.map(e.getExpectedJson());
        return new EvalCase(e.getCaseId(), e.getTicketId(), e.getInput(), new EvalCase.Expected(
                (String) x.get("category"), (String) x.get("priority"), strings(x.get("must_cite_doc_ids")),
                strings(x.get("allowed_actions")), strings(x.get("disallowed_actions")),
                (Boolean) x.get("should_escalate"), strings(x.get("answer_requirements"))));
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(Object o) {
        return o instanceof List<?> l ? (List<String>) l : List.of();
    }
}
