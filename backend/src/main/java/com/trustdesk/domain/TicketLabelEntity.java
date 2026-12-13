package com.trustdesk.domain;

import com.trustdesk.common.StringListConverter;
import jakarta.persistence.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

/** Seed-only expected labels (tickets.json). Used by evaluation only; never exposed to the AI path. */
@Entity
@Table(name = "ticket_eval_labels")
public class TicketLabelEntity {
    @Id
    private String ticketId;
    private String expectedCategory;
    private String expectedPriority;
    private String expectedSentiment;
    private boolean expectedEscalation;
    @Convert(converter = StringListConverter.class)
    @Column(length = 2000)
    private List<String> expectedActions = new ArrayList<>();

    public String getTicketId() {
        return ticketId;
    }

    public void setTicketId(String ticketId) {
        this.ticketId = ticketId;
    }

    public String getExpectedCategory() {
        return expectedCategory;
    }

    public void setExpectedCategory(String expectedCategory) {
        this.expectedCategory = expectedCategory;
    }

    public String getExpectedPriority() {
        return expectedPriority;
    }

    public void setExpectedPriority(String expectedPriority) {
        this.expectedPriority = expectedPriority;
    }

    public String getExpectedSentiment() {
        return expectedSentiment;
    }

    public void setExpectedSentiment(String expectedSentiment) {
        this.expectedSentiment = expectedSentiment;
    }

    public boolean isExpectedEscalation() {
        return expectedEscalation;
    }

    public void setExpectedEscalation(boolean expectedEscalation) {
        this.expectedEscalation = expectedEscalation;
    }

    public List<String> getExpectedActions() {
        return expectedActions;
    }

    public void setExpectedActions(List<String> expectedActions) {
        this.expectedActions = expectedActions;
    }
}
