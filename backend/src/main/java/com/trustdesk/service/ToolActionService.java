package com.trustdesk.service;

import com.trustdesk.common.ApiException;
import com.trustdesk.common.Ids;
import com.trustdesk.common.Json;
import com.trustdesk.core.guardrail.GuardrailFinding;
import com.trustdesk.core.guardrail.GuardrailFlag;
import com.trustdesk.core.guardrail.GuardrailReport;
import com.trustdesk.core.tool.ToolValidationResult;
import com.trustdesk.domain.ApprovalEntity;
import com.trustdesk.domain.TicketEntity;
import com.trustdesk.domain.ToolActionEntity;
import com.trustdesk.repo.ApprovalRepository;
import com.trustdesk.repo.ToolActionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Approval-gated tool actions with idempotency.
 * <ol>
 *   <li>request: validate against the catalog + ticket category + guardrails; same idempotency key => same action</li>
 *   <li>sensitive tools (create_replacement_order, start_refund_review, ...) wait in approval_required</li>
 *   <li>approve (support_manager/admin) => Approval row + execution; approving again is a no-op</li>
 * </ol>
 */
@Service
public class ToolActionService {

    private final ToolActionRepository actions;
    private final ApprovalRepository approvals;
    private final PipelineService pipeline;
    private final TicketContextService contexts;
    private final MockToolExecutor executor;
    private final TraceService traces;

    public ToolActionService(ToolActionRepository actions, ApprovalRepository approvals, PipelineService pipeline, TicketContextService contexts, MockToolExecutor executor, TraceService traces) {
        this.actions = actions;
        this.approvals = approvals;
        this.pipeline = pipeline;
        this.contexts = contexts;
        this.executor = executor;
        this.traces = traces;
    }


    public record RequestOutcome(Map<String, Object> action, boolean replayed) {
    }

    /** Not wrapped in one transaction on purpose: a unique-key race must not poison the session (see catch below). */
    public RequestOutcome request(String ticketId, String toolName, Map<String, Object> payloadIn, String headerKey,
                                  String actor, String source) {
        TicketEntity ticket = contexts.ticket(ticketId);
        Map<String, Object> payload = new LinkedHashMap<>(payloadIn == null ? Map.of() : payloadIn);
        String key = headerKey != null && !headerKey.isBlank() ? headerKey : (String) payload.get("idempotency_key");
        if (key == null || key.isBlank()) {
            throw ApiException.validation("idempotency_key is required (payload field or Idempotency-Key header)", List.of());
        }
        payload.put("idempotency_key", key);
        if ("escalate_to_human".equals(toolName)) payload.putIfAbsent("ticket_id", ticketId);

        // Idempotency: an existing action with this key is returned as-is (no duplicate side effects).
        Optional<ToolActionEntity> existing = actions.findByIdempotencyKey(key);
        if (existing.isPresent()) return replay(existing.get(), ticketId, toolName, payload);

        GuardrailReport input = pipeline.get().guardrails().scanCustomerMessage(ticket.getSubject() + "\n" + ticket.getBody());
        ToolValidationResult v = pipeline.get().tools().validate(toolName, payload, ticket.getCategory(), input.flags());
        if (!v.valid()) {
            if (v.guardrailBlocked()) {
                traces.record(TraceService.TraceData.builder().ticketId(ticketId).runType("tool_execution").status("blocked")
                        .toolCalls(List.of(Map.of("tool_name", toolName, "status", "blocked", "errors", v.errors())))
                        .guardrails(input.with(List.of(new GuardrailFinding(GuardrailFlag.UNSAFE_ACTION_BLOCKED, toolName, "tool_policy"))))
                        .provider("policy").model("tool-validator").actor(actor).build());
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "GUARDRAIL_BLOCKED", "Action blocked by guardrails", v.errors());
            }
            if (v.spec() == null) throw ApiException.notFound("Tool", toolName);
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Tool action is not allowed", v.errors());
        }

        ToolActionEntity a = new ToolActionEntity();
        a.setActionId(Ids.newId("act"));
        a.setTicketId(ticketId);
        a.setToolName(toolName);
        a.setPayloadJson(Json.write(payload));
        a.setRiskLevel(v.spec().riskLevel());
        a.setRequiresHumanApproval(v.spec().requiresHumanApproval());
        a.setStatus(v.spec().requiresHumanApproval() ? "approval_required" : "requested");
        a.setIdempotencyKey(key);
        a.setRequestedBy(actor);
        a.setSource(source == null ? "human" : source);
        a.setCreatedAt(Instant.now());
        a.setUpdatedAt(Instant.now());
        try {
            a = actions.saveAndFlush(a);
        } catch (DataIntegrityViolationException race) {
            // concurrent retry with the same key won the insert
            return replay(actions.findByIdempotencyKey(key).orElseThrow(() -> race), ticketId, toolName, payload);
        }

        if (!a.isRequiresHumanApproval()) {
            execute(a, actor); // low-risk tools (escalate_to_human, open_carrier_investigation) run immediately
        }
        return new RequestOutcome(view(a), false);
    }

    @Transactional
    public Map<String, Object> approve(String actionId, String reviewer, String role, String reason) {
        ToolActionEntity a = find(actionId);
        if ("executed".equals(a.getStatus())) return view(a); // idempotent approve
        if (!"approval_required".equals(a.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Action is " + a.getStatus() + " and cannot be approved");
        }
        saveApproval(a, reviewer, role, "approved", reason);
        a.setStatus("approved");
        a.setUpdatedAt(Instant.now());
        actions.save(a);
        execute(a, reviewer);
        return view(a);
    }

    @Transactional
    public Map<String, Object> reject(String actionId, String reviewer, String role, String reason) {
        ToolActionEntity a = find(actionId);
        if ("rejected".equals(a.getStatus())) return view(a);
        if (!"approval_required".equals(a.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Action is " + a.getStatus() + " and cannot be rejected");
        }
        saveApproval(a, reviewer, role, "rejected", reason);
        a.setStatus("rejected");
        a.setUpdatedAt(Instant.now());
        actions.save(a);
        return view(a);
    }

    public Map<String, Object> get(String actionId) {
        return view(find(actionId));
    }

    public List<Map<String, Object>> forTicket(String ticketId) {
        return actions.findByTicketIdOrderByCreatedAtDesc(ticketId).stream().map(this::view).toList();
    }

    // ------------------------------------------------------------------

    /** Executes via the (mock) downstream system; failures are stored as status=failed with the error in result. */
    private void execute(ToolActionEntity a, String actor) {
        Map<String, Object> payload = Json.map(a.getPayloadJson());
        try {
            Map<String, Object> result = executor.execute(a.getToolName(), payload, a.getIdempotencyKey());
            a.setResultJson(Json.write(result));
            a.setStatus("executed");
            a.setExecutedAt(Instant.now());
        } catch (RuntimeException e) {
            a.setStatus("failed");
            a.setResultJson(Json.write(Map.of("error", String.valueOf(e.getMessage()))));
        }
        a.setUpdatedAt(Instant.now());
        actions.save(a);
        traces.record(TraceService.TraceData.builder().ticketId(a.getTicketId()).runType("tool_execution").status(a.getStatus())
                .toolCalls(List.of(Map.of("action_id", a.getActionId(), "tool_name", a.getToolName(), "status", a.getStatus(),
                        "idempotency_key", a.getIdempotencyKey())))
                .provider("tool-executor").model("mock").output(Json.tree(a.getResultJson())).actor(actor).build());
    }

    private RequestOutcome replay(ToolActionEntity a, String ticketId, String toolName, Map<String, Object> payload) {
        Map<String, Object> stored = Json.map(a.getPayloadJson());
        if (!a.getTicketId().equals(ticketId) || !a.getToolName().equals(toolName) || !sameNumbersAware(stored, payload)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT",
                    "idempotency_key '" + a.getIdempotencyKey() + "' was already used for a different request", List.of(a.getActionId()));
        }
        return new RequestOutcome(view(a), true);
    }

    /** Compares payloads treating 8999 and 8999.0 / "8999" as equal (JSON round-trips change number types). */
    private static boolean sameNumbersAware(Map<String, Object> a, Map<String, Object> b) {
        if (!a.keySet().equals(b.keySet())) return false;
        for (String k : a.keySet()) {
            if (!String.valueOf(norm(a.get(k))).equals(String.valueOf(norm(b.get(k))))) return false;
        }
        return true;
    }

    private static Object norm(Object v) {
        if (v instanceof Number n) return new java.math.BigDecimal(n.toString()).stripTrailingZeros().toPlainString();
        return v;
    }

    private void saveApproval(ToolActionEntity a, String reviewer, String role, String decision, String reason) {
        ApprovalEntity ap = new ApprovalEntity();
        ap.setApprovalId(Ids.newId("appr"));
        ap.setActionId(a.getActionId());
        ap.setReviewerId(reviewer);
        ap.setReviewerRole(role);
        ap.setDecision(decision);
        ap.setReason(reason);
        ap.setCreatedAt(Instant.now());
        approvals.save(ap);
    }

    private ToolActionEntity find(String actionId) {
        return actions.findById(actionId).orElseThrow(() -> ApiException.notFound("Action", actionId));
    }

    private Map<String, Object> view(ToolActionEntity a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("action_id", a.getActionId());
        m.put("ticket_id", a.getTicketId());
        m.put("tool_name", a.getToolName());
        m.put("payload", Json.map(a.getPayloadJson()));
        m.put("risk_level", a.getRiskLevel());
        m.put("requires_human_approval", a.isRequiresHumanApproval());
        m.put("status", a.getStatus());
        m.put("idempotency_key", a.getIdempotencyKey());
        m.put("requested_by", a.getRequestedBy());
        m.put("source", a.getSource());
        m.put("result", Json.tree(a.getResultJson()));
        m.put("created_at", a.getCreatedAt());
        m.put("executed_at", a.getExecutedAt());
        m.put("approvals", approvals.findByActionIdOrderByCreatedAtAsc(a.getActionId()).stream().map(ap -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("approval_id", ap.getApprovalId());
            x.put("reviewer_id", ap.getReviewerId());
            x.put("reviewer_role", ap.getReviewerRole());
            x.put("decision", ap.getDecision());
            x.put("reason", ap.getReason());
            x.put("created_at", ap.getCreatedAt());
            return x;
        }).toList());
        return m;
    }
}
