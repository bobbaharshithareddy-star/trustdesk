package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "eval_runs")
public class EvalRunEntity {
    @Id
    private String evalRunId;
    /** running | completed | failed */
    private String status;
    private Instant startedAt;
    private Instant completedAt;
    private int totalCases;
    private int passedCases;
    @Column(length = 4000)
    private String metricsJson;
    @Column(length = 200000)
    private String caseResultsJson;
    @Column(length = 4000)
    private String adversarialJson;
    private String provider;
    private String triggeredBy;
    @Column(length = 2000)
    private String error;

    public String getEvalRunId() {
        return evalRunId;
    }

    public void setEvalRunId(String evalRunId) {
        this.evalRunId = evalRunId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public int getTotalCases() {
        return totalCases;
    }

    public void setTotalCases(int totalCases) {
        this.totalCases = totalCases;
    }

    public int getPassedCases() {
        return passedCases;
    }

    public void setPassedCases(int passedCases) {
        this.passedCases = passedCases;
    }

    public String getMetricsJson() {
        return metricsJson;
    }

    public void setMetricsJson(String metricsJson) {
        this.metricsJson = metricsJson;
    }

    public String getCaseResultsJson() {
        return caseResultsJson;
    }

    public void setCaseResultsJson(String caseResultsJson) {
        this.caseResultsJson = caseResultsJson;
    }

    public String getAdversarialJson() {
        return adversarialJson;
    }

    public void setAdversarialJson(String adversarialJson) {
        this.adversarialJson = adversarialJson;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getTriggeredBy() {
        return triggeredBy;
    }

    public void setTriggeredBy(String triggeredBy) {
        this.triggeredBy = triggeredBy;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }
}
