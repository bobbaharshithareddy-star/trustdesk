package com.trustdesk.service;

import com.trustdesk.common.ApiException;
import com.trustdesk.common.Ids;
import com.trustdesk.common.Json;
import com.trustdesk.core.ai.TriageOutput;
import com.trustdesk.core.model.TicketContext;
import com.trustdesk.core.pipeline.DraftRun;
import com.trustdesk.core.retrieval.SearchHit;
import com.trustdesk.domain.ApprovalEntity;
import com.trustdesk.domain.DraftEntity;
import com.trustdesk.domain.TriageResultEntity;
import com.trustdesk.repo.ApprovalRepository;
import com.trustdesk.repo.DraftRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class DraftService {

    private final PipelineService pipeline;
    private final TicketContextService contexts;
    private final TriageService triageService;
    private final DraftRepository drafts;
    private final ApprovalRepository approvals;
    private final TraceService traces;

    public DraftService(PipelineService pipeline, TicketContextService contexts, TriageService triageService, DraftRepository drafts, ApprovalRepository approvals, TraceService traces) {
        this.pipeline = pipeline;
        this.contexts = contexts;
        this.triageService = triageService;
        this.drafts = drafts;
        this.approvals = approvals;
        this.traces = traces;
    }


    /** Generates a grounded, cited draft. Runs triage first if the ticket has not been triaged yet. */
    @Transactional
    public Map<String, Object> generate(String ticketId, String actor) {
        TicketContext ctx = contexts.context(ticketId);
        TriageResultEntity triage = triageService.latest(ticketId).orElse(null);
        if (triage == null) {
            triageService.triage(ticketId, actor);
            triage = triageService.latest(ticketId).orElseThrow();
        }
        TriageOutput t = new TriageOutput(triage.getCategory(), triage.getPriority(), triage.getSentiment(), triage.getReasonSummary());
        DraftRun run = pipeline.get().draft(ctx, t);

        List<Map<String, Object>> toolCalls = new ArrayList<>();
        run.recommendedActions().forEach(a -> toolCalls.add(Map.of("tool_name", a.toolName(), "status", "recommended",
                "requires_human_approval", a.requiresHumanApproval(), "payload", a.payload())));
        run.blockedActions().forEach(b -> toolCalls.add(Map.of("tool_name", b.toolName(), "status", "blocked", "reason", b.reason())));

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("citations", run.citations());
        output.put("should_escalate", run.escalation().shouldEscalate());
        output.put("escalation_reason", run.escalation().reason());
        output.put("fallback_used", run.fallbackUsed());
        output.put("notes", run.notes());

        var trace = traces.record(TraceService.TraceData.builder()
                .ticketId(ticketId).runType("draft_reply").status(run.status())
                .retrievedDocIds(run.retrieved().stream().map(SearchHit::docId).toList())
                .blockedDocIds(run.blockedDocIds()).toolCalls(toolCalls).guardrails(run.guardrails())
                .provider(run.provider()).model(run.model()).latencyMs(run.latencyMs()).output(output).actor(actor).build());

        DraftEntity d = new DraftEntity();
        d.setDraftId(Ids.newId("draft"));
        d.setTicketId(ticketId);
        d.setStatus(run.status());
        d.setBody(run.body());
        d.setCitations(new ArrayList<>(run.citations()));
        d.setRecommendedActionsJson(Json.write(run.recommendedActions()));
        d.setBlockedActionsJson(Json.write(run.blockedActions()));
        d.setShouldEscalate(run.escalation().shouldEscalate());
        d.setEscalationReason(run.escalation().reason());
        d.setRunId(trace.getRunId());
        d.setCreatedBy(actor);
        d.setCreatedAt(Instant.now());
        drafts.save(d);

        Map<String, Object> view = view(d);
        view.put("retrieved", run.retrieved());
        view.put("blocked_doc_ids", run.blockedDocIds());
        view.put("guardrail_status", run.guardrails().status());
        view.put("guardrail_findings", run.guardrails().findings());
        view.put("provider", run.provider());
        return view;
    }

    /** Good-to-have draft lifecycle: approve / reject / edit, with reviewer and reason. */
    @Transactional
    public Map<String, Object> review(String draftId, String decision, String reason, String editedBody, String reviewer, String role) {
        DraftEntity d = drafts.findById(draftId).orElseThrow(() -> ApiException.notFound("Draft", draftId));
        if (!List.of("approved", "rejected", "edited").contains(decision)) {
            throw ApiException.validation("decision must be approved, rejected or edited", List.of());
        }
        if (List.of("approved", "rejected").contains(d.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Draft already " + d.getStatus());
        }
        if ("edited".equals(decision)) {
            if (editedBody == null || editedBody.isBlank()) throw ApiException.validation("body is required for edits", List.of());
            d.setBody(editedBody);
        }
        d.setStatus(decision);
        d.setReviewedBy(reviewer);
        d.setReviewedAt(Instant.now());
        d.setReviewReason(reason);
        drafts.save(d);

        ApprovalEntity a = new ApprovalEntity();
        a.setApprovalId(Ids.newId("appr"));
        a.setDraftId(draftId);
        a.setReviewerId(reviewer);
        a.setReviewerRole(role);
        a.setDecision(decision.equals("edited") ? "needs_changes" : decision);
        a.setReason(reason);
        a.setCreatedAt(Instant.now());
        approvals.save(a);
        return view(d);
    }

    public List<Map<String, Object>> forTicket(String ticketId) {
        return drafts.findByTicketIdOrderByCreatedAtDesc(ticketId).stream().map(DraftService::view).toList();
    }

    public Optional<DraftEntity> latest(String ticketId) {
        return drafts.findFirstByTicketIdOrderByCreatedAtDesc(ticketId);
    }

    public static Map<String, Object> view(DraftEntity d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("draft_id", d.getDraftId());
        m.put("ticket_id", d.getTicketId());
        m.put("status", d.getStatus());
        m.put("body", d.getBody());
        m.put("citations", d.getCitations());
        m.put("recommended_actions", Json.tree(d.getRecommendedActionsJson()));
        m.put("blocked_actions", Json.tree(d.getBlockedActionsJson()));
        m.put("should_escalate", d.isShouldEscalate());
        m.put("escalation_reason", d.getEscalationReason());
        m.put("run_id", d.getRunId());
        m.put("created_at", d.getCreatedAt());
        m.put("reviewed_by", d.getReviewedBy());
        m.put("review_reason", d.getReviewReason());
        return m;
    }
}
