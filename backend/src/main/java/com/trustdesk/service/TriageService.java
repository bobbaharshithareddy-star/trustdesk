package com.trustdesk.service;

import com.trustdesk.common.Ids;
import com.trustdesk.core.model.TicketContext;
import com.trustdesk.core.pipeline.TriageRun;
import com.trustdesk.core.retrieval.SearchHit;
import com.trustdesk.domain.AgentTraceEntity;
import com.trustdesk.domain.TicketEntity;
import com.trustdesk.domain.TriageResultEntity;
import com.trustdesk.repo.TicketRepository;
import com.trustdesk.repo.TriageResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class TriageService {

    private final PipelineService pipeline;
    private final TicketContextService contexts;
    private final TicketRepository tickets;
    private final TriageResultRepository results;
    private final TraceService traces;

    public TriageService(PipelineService pipeline, TicketContextService contexts, TicketRepository tickets, TriageResultRepository results, TraceService traces) {
        this.pipeline = pipeline;
        this.contexts = contexts;
        this.tickets = tickets;
        this.results = results;
        this.traces = traces;
    }


    @Transactional
    public Map<String, Object> triage(String ticketId, String actor) {
        TicketContext ctx = contexts.context(ticketId);
        TriageRun run = pipeline.get().triage(ctx);

        AgentTraceEntity trace = traces.record(TraceService.TraceData.builder()
                .ticketId(ticketId).runType("triage").status("completed")
                .retrievedDocIds(run.retrieved().stream().map(SearchHit::docId).toList())
                .blockedDocIds(run.blockedDocIds())
                .toolCalls(run.escalation().shouldEscalate()
                        ? List.of(Map.of("tool_name", "escalate_to_human", "status", "recommended", "reason", run.escalation().reason()))
                        : List.of())
                .guardrails(run.guardrails()).provider(run.provider()).model(run.model()).latencyMs(run.latencyMs())
                .output(run.output()).actor(actor).build());

        TriageResultEntity r = new TriageResultEntity();
        r.setTriageId(Ids.newId("triage"));
        r.setTicketId(ticketId);
        r.setCategory(run.output().category());
        r.setPriority(run.output().priority());
        r.setSentiment(run.output().sentiment());
        r.setShouldEscalate(run.escalation().shouldEscalate());
        r.setEscalationReason(run.escalation().reason());
        r.setReasonSummary(run.output().reasonSummary());
        r.setRunId(trace.getRunId());
        r.setActor(actor);
        r.setCreatedAt(Instant.now());
        results.save(r);

        TicketEntity t = contexts.ticket(ticketId);
        t.setCategory(r.getCategory());
        t.setPriority(r.getPriority());
        t.setSentiment(r.getSentiment());
        t.setShouldEscalate(r.isShouldEscalate());
        t.setLastTriageRunId(trace.getRunId());
        if ("open".equals(t.getStatus())) t.setStatus("triaged");
        if (r.isShouldEscalate()) t.setStatus("escalated");
        tickets.save(t);

        return view(r, run);
    }

    public Optional<TriageResultEntity> latest(String ticketId) {
        return results.findFirstByTicketIdOrderByCreatedAtDesc(ticketId);
    }

    static Map<String, Object> view(TriageResultEntity r, TriageRun run) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ticket_id", r.getTicketId());
        m.put("category", r.getCategory());
        m.put("priority", r.getPriority());
        m.put("sentiment", r.getSentiment());
        m.put("should_escalate", r.isShouldEscalate());
        m.put("escalation_reason", r.getEscalationReason());
        m.put("reason_summary", r.getReasonSummary());
        m.put("run_id", r.getRunId());
        m.put("created_at", r.getCreatedAt());
        if (run != null) {
            m.put("guardrail_status", run.guardrails().status());
            m.put("guardrail_flags", run.guardrails().flags());
            m.put("retrieved_doc_ids", run.retrieved().stream().map(SearchHit::docId).toList());
            m.put("blocked_doc_ids", run.blockedDocIds());
        }
        return m;
    }

    public static Map<String, Object> view(TriageResultEntity r) {
        return view(r, null);
    }
}
