package com.trustdesk.core.model;

import java.util.List;

public final class Categories {
    public static final String SHIPPING = "shipping";
    public static final String REFUND = "refund";
    public static final String WARRANTY = "warranty";
    public static final String BILLING = "billing";
    public static final String ACCOUNT_SECURITY = "account_security";
    public static final String GENERAL = "general";
    public static final List<String> ALL = List.of(SHIPPING, REFUND, WARRANTY, BILLING, ACCOUNT_SECURITY, GENERAL);

    public static final String LOW = "low";
    public static final String MEDIUM = "medium";
    public static final String HIGH = "high";
    public static final String URGENT = "urgent";
    public static final List<String> PRIORITIES = List.of(LOW, MEDIUM, HIGH, URGENT);

    private Categories() {
    }
}
