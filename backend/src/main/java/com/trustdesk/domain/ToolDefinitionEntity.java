package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tool_definitions")
public class ToolDefinitionEntity {
    @Id
    private String toolName;
    @Column(length = 1000)
    private String description;
    private String riskLevel;
    private boolean requiresHumanApproval;
    @Convert(converter = StringListConverter.class)
    @Column(length = 2000)
    private List<String> allowedCategories = new ArrayList<>();
    @Convert(converter = StringListConverter.class)
    @Column(length = 2000)
    private List<String> requiredFields = new ArrayList<>();
    private Integer maxAmountInr;

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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

    public List<String> getAllowedCategories() {
        return allowedCategories;
    }

    public void setAllowedCategories(List<String> allowedCategories) {
        this.allowedCategories = allowedCategories;
    }

    public List<String> getRequiredFields() {
        return requiredFields;
    }

    public void setRequiredFields(List<String> requiredFields) {
        this.requiredFields = requiredFields;
    }

    public Integer getMaxAmountInr() {
        return maxAmountInr;
    }

    public void setMaxAmountInr(Integer maxAmountInr) {
        this.maxAmountInr = maxAmountInr;
    }
}
