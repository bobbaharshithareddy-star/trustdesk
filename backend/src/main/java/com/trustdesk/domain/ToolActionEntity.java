package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

/** A requested tool action. idempotency_key is unique so retries can never create duplicates. */
@Entity
@Table(name = "tool_actions",
        uniqueConstraints = @UniqueConstraint(name = "uk_tool_action_idempotency", columnNames = "idempotencyKey"),
        indexes = @Index(columnList = "ticketId"))
public class ToolActionEntity {
    @Id
    private String actionId;
    private String ticketId;
    private String toolName;
    @Column(length = 20000)
    private String payloadJson;
    private String riskLevel;
    private boolean requiresHumanApproval;
    /** requested | approval_required | approved | rejected | executed | failed */
    private String status;
    @Column(nullable = false)
    private String idempotencyKey;
    private String requestedBy;
    /** ai_recommendation | human */
    private String source;
    @Column(length = 20000)
    private String resultJson;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant executedAt;
    @Version
    private Long version;

    public String getActionId() {
        return actionId;
    }

    public void setActionId(String actionId) {
        this.actionId = actionId;
    }

    public String getTicketId() {
        return ticketId;
    }

    public void setTicketId(String ticketId) {
        this.ticketId = ticketId;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public void setPayloadJson(String payloadJson) {
        this.payloadJson = payloadJson;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public void setRiskLevel(String riskLevel) {
        this.riskLevel = riskLevel;
    }

    public boolean isRequiresHumanApproval() {
        return requiresHumanApproval;
    }

    public void setRequiresHumanApproval(boolean requiresHumanApproval) {
        this.requiresHumanApproval = requiresHumanApproval;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(String requestedBy) {
        this.requestedBy = requestedBy;
    }

    public String getResultJson() {
        return resultJson;
    }

    public void setResultJson(String resultJson) {
        this.resultJson = resultJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
