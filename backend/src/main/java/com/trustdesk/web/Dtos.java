package com.trustdesk.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.Map;

/** Request bodies. @JsonProperty is explicit so snake_case works regardless of Jackson record quirks. */
public final class Dtos {
    private Dtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record CreateTicketRequest(@JsonProperty("customer_id") String customerId,
                                      @JsonProperty("order_id") String orderId,
                                      String channel,
                                      @NotBlank String subject,
                                      @NotBlank String body) {
    }

    public record ActionRequest(@NotBlank @JsonProperty("tool_name") String toolName,
                                Map<String, Object> payload) {
    }

    public record DecisionRequest(String reason) {
    }

    public record DraftReviewRequest(@NotBlank String decision, String reason, String body) {
    }

    public record IngestDocument(@JsonProperty("doc_id") String docId, String title, @NotBlank String content,
                                 @JsonProperty("source_path") String sourcePath, String version, String audience) {
    }

    public record IngestRequest(@NotEmpty List<@Valid IngestDocument> documents) {
    }

    public record EvalRunRequest(@JsonProperty("case_ids") List<String> caseIds, @JsonProperty("wait") Boolean waitForCompletion) {
    }
}
