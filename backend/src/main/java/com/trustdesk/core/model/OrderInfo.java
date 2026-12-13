package com.trustdesk.core.model;

import java.time.LocalDate;
import java.util.List;

public record OrderInfo(String orderId, String customerId, String status, LocalDate placedAt, LocalDate deliveredAt,
                        LocalDate eligibleReturnUntil, long total, String currency, String paymentStatus,
                        String trackingNumber, List<OrderItemInfo> items) {

    public OrderItemInfo primaryItem() {
        return items == null || items.isEmpty() ? null : items.get(0);
    }

    public boolean hasNonReturnableItem() {
        return items != null && items.stream().anyMatch(OrderItemInfo::isNonReturnable);
    }

    public String primaryItemName() {
        OrderItemInfo item = primaryItem();
        return item == null ? "item" : item.name();
    }
}
