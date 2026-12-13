package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

/** Support ticket. The original customer message (subject/body) is never modified after creation. */
@Entity
@Table(name = "tickets")
public class TicketEntity {
    @Id
    private String ticketId;
    private String customerId;
    private String orderId;
    private String channel;
    @Column(length = 1000)
    private String subject;
    @Column(length = 20000, updatable = false)
    private String body;
    private OffsetDateTime createdAt;
    private String status;
    // latest AI triage snapshot (full history lives in triage_results + agent_traces)
    private String category;
    private String priority;
    private String sentiment;
    private Boolean shouldEscalate;
    private String lastTriageRunId;

    public String getTicketId() {
        return ticketId;
    }

    public void setTicketId(String ticketId) {
        this.ticketId = ticketId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getSentiment() {
        return sentiment;
    }

    public void setSentiment(String sentiment) {
        this.sentiment = sentiment;
    }

    public Boolean getShouldEscalate() {
        return shouldEscalate;
    }

    public void setShouldEscalate(Boolean shouldEscalate) {
        this.shouldEscalate = shouldEscalate;
    }

    public String getLastTriageRunId() {
        return lastTriageRunId;
    }

    public void setLastTriageRunId(String lastTriageRunId) {
        this.lastTriageRunId = lastTriageRunId;
    }
}
