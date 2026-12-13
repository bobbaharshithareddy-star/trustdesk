package com.trustdesk.core.model;

public record OrderItemInfo(String sku, String name, int quantity, String category, boolean finalSale) {
    /** Software, downloadable products and gift cards are non-returnable per KB-REFUND-001. */
    public boolean isNonReturnable() {
        if (finalSale) return true;
        String c = category == null ? "" : category.toLowerCase();
        return c.equals("software") || c.equals("downloadable") || c.equals("gift_card");
    }
}
