package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "drafts", indexes = @Index(columnList = "ticketId"))
public class DraftEntity {
    @Id
    private String draftId;
    private String ticketId;
    /** generated | escalated | edited | approved | rejected */
    private String status;
    @Column(length = 20000)
    private String body;
    @Convert(converter = StringListConverter.class)
    @Column(length = 2000)
    private List<String> citations = new ArrayList<>();
    @Column(length = 20000)
    private String recommendedActionsJson;
    @Column(length = 20000)
    private String blockedActionsJson;
    private boolean shouldEscalate;
    @Column(length = 2000)
    private String escalationReason;
    private String runId;
    private String createdBy;
    private Instant createdAt;
    private String reviewedBy;
    private Instant reviewedAt;
    @Column(length = 2000)
    private String reviewReason;

    public String getDraftId() {
        return draftId;
    }

    public void setDraftId(String draftId) {
        this.draftId = draftId;
    }

    public String getTicketId() {
        return ticketId;
    }

    public void setTicketId(String ticketId) {
        this.ticketId = ticketId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public List<String> getCitations() {
        return citations;
    }

    public void setCitations(List<String> citations) {
        this.citations = citations;
    }

    public String getRecommendedActionsJson() {
        return recommendedActionsJson;
    }

    public void setRecommendedActionsJson(String recommendedActionsJson) {
        this.recommendedActionsJson = recommendedActionsJson;
    }

    public String getBlockedActionsJson() {
        return blockedActionsJson;
    }

    public void setBlockedActionsJson(String blockedActionsJson) {
        this.blockedActionsJson = blockedActionsJson;
    }

    public boolean isShouldEscalate() {
        return shouldEscalate;
    }

    public void setShouldEscalate(boolean shouldEscalate) {
        this.shouldEscalate = shouldEscalate;
    }

    public String getEscalationReason() {
        return escalationReason;
    }

    public void setEscalationReason(String escalationReason) {
        this.escalationReason = escalationReason;
    }

    public String getRunId() {
        return runId;
    }

    public void setRunId(String runId) {
        this.runId = runId;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public void setReviewedBy(String reviewedBy) {
        this.reviewedBy = reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    public void setReviewReason(String reviewReason) {
        this.reviewReason = reviewReason;
    }
}
