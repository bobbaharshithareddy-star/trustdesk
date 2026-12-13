package com.trustdesk.service;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Simulated downstream systems (order management, payments ops, carrier API...). Results are derived from the
 * idempotency key, so re-executing the same request yields the same external reference.
 */
@Component
public class MockToolExecutor {

    public Map<String, Object> execute(String toolName, Map<String, Object> payload, String idempotencyKey) {
        String ref = UUID.nameUUIDFromBytes(idempotencyKey.getBytes(StandardCharsets.UTF_8)).toString().substring(0, 8);
        Map<String, Object> result = new LinkedHashMap<>();
        switch (toolName) {
            case "create_replacement_order" -> {
                result.put("replacement_order_id", "rep_" + ref);
                result.put("original_order_id", payload.get("order_id"));
                result.put("sku", payload.get("sku"));
                result.put("message", "Replacement order created (simulated)");
            }
            case "start_refund_review" -> {
                result.put("refund_review_id", "rr_" + ref);
                result.put("order_id", payload.get("order_id"));
                result.put("amount", payload.get("amount"));
                result.put("message", "Refund review opened for payment operations. No money has been moved yet (simulated)");
            }
            case "open_carrier_investigation" -> {
                result.put("investigation_id", "ci_" + ref);
                result.put("tracking_number", payload.get("tracking_number"));
                result.put("message", "Carrier investigation opened (simulated)");
            }
            case "escalate_to_human" -> {
                result.put("escalation_id", "esc_" + ref);
                result.put("queue", payload.get("queue"));
                result.put("message", "Ticket routed to a human specialist (simulated)");
            }
            case "issue_coupon" -> {
                result.put("coupon_code", "TD-" + ref.toUpperCase());
                result.put("amount", payload.get("amount"));
            }
            case "lock_account" -> {
                result.put("lock_id", "lock_" + ref);
                result.put("customer_id", payload.get("customer_id"));
            }
            default -> throw new IllegalArgumentException("No executor for tool " + toolName);
        }
        result.put("executed_at", Instant.now().toString());
        return result;
    }
}
