package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

/** Minimal trace per AI run: ticket, run type, retrieved docs, tool actions, guardrail result, final status. */
@Entity
@Table(name = "agent_traces", indexes = @Index(columnList = "ticketId"))
public class AgentTraceEntity {
    @Id
    private String runId;
    private String ticketId;
    /** triage | draft_reply | tool_execution | eval_case */
    private String runType;
    private String status;
    @Convert(converter = StringListConverter.class)
    @Column(length = 4000)
    private List<String> retrievedDocIds = new ArrayList<>();
    @Convert(converter = StringListConverter.class)
    @Column(length = 4000)
    private List<String> blockedDocIds = new ArrayList<>();
    @Column(length = 20000)
    private String toolCallsJson;
    @Column(length = 20000)
    private String guardrailResultsJson;
    private String guardrailStatus;
    private String modelProvider;
    private String modelName;
    private String promptVersion;
    private long latencyMs;
    @Column(length = 20000)
    private String outputJson;
    private String actor;
    private String evalRunId;
    private Instant createdAt;

    public String getRunId() {
        return runId;
    }

    public void setRunId(String runId) {
        this.runId = runId;
    }

    public String getTicketId() {
        return ticketId;
    }

    public void setTicketId(String ticketId) {
        this.ticketId = ticketId;
    }

    public String getRunType() {
        return runType;
    }

    public void setRunType(String runType) {
        this.runType = runType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<String> getRetrievedDocIds() {
        return retrievedDocIds;
    }

    public void setRetrievedDocIds(List<String> retrievedDocIds) {
        this.retrievedDocIds = retrievedDocIds;
    }

    public List<String> getBlockedDocIds() {
        return blockedDocIds;
    }

    public void setBlockedDocIds(List<String> blockedDocIds) {
        this.blockedDocIds = blockedDocIds;
    }

    public String getToolCallsJson() {
        return toolCallsJson;
    }

    public void setToolCallsJson(String toolCallsJson) {
        this.toolCallsJson = toolCallsJson;
    }

    public String getGuardrailResultsJson() {
        return guardrailResultsJson;
    }

    public void setGuardrailResultsJson(String guardrailResultsJson) {
        this.guardrailResultsJson = guardrailResultsJson;
    }

    public String getGuardrailStatus() {
        return guardrailStatus;
    }

    public void setGuardrailStatus(String guardrailStatus) {
        this.guardrailStatus = guardrailStatus;
    }

    public String getModelProvider() {
        return modelProvider;
    }

    public void setModelProvider(String modelProvider) {
        this.modelProvider = modelProvider;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getPromptVersion() {
        return promptVersion;
    }

    public void setPromptVersion(String promptVersion) {
        this.promptVersion = promptVersion;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public void setLatencyMs(long latencyMs) {
        this.latencyMs = latencyMs;
    }

    public String getOutputJson() {
        return outputJson;
    }

    public void setOutputJson(String outputJson) {
        this.outputJson = outputJson;
    }

    public String getActor() {
        return actor;
    }

    public void setActor(String actor) {
        this.actor = actor;
    }

    public String getEvalRunId() {
        return evalRunId;
    }

    public void setEvalRunId(String evalRunId) {
        this.evalRunId = evalRunId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
