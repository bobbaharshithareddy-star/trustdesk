package com.trustdesk.core.model;

import java.util.List;

/** Immutable view of a customer used by the AI/policy core (no persistence concerns). */
public record CustomerInfo(String customerId, String name, String email, String tier, String country,
                           java.time.LocalDate createdAt, boolean verified, List<String> tags) {
    public boolean isGold() {
        return "gold".equalsIgnoreCase(tier);
    }

    public String firstName() {
        if (name == null || name.isBlank()) return "there";
        return name.trim().split("\\s+")[0];
    }
}
