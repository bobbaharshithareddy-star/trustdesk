package com.trustdesk.service;

import com.trustdesk.common.ApiException;
import com.trustdesk.common.Ids;
import com.trustdesk.common.Json;
import com.trustdesk.core.guardrail.GuardrailReport;
import com.trustdesk.domain.AgentTraceEntity;
import com.trustdesk.repo.AgentTraceRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Writes and reads agent run traces (audit trail for every AI decision and tool execution). */
@Service
public class TraceService {

    public static final String PROMPT_VERSION = "trustdesk-v1";

    private final AgentTraceRepository repo;

    public TraceService(AgentTraceRepository repo) {
        this.repo = repo;
    }


    public record TraceData(String ticketId, String runType, String status, List<String> retrievedDocIds,
                            List<String> blockedDocIds, List<?> toolCalls, GuardrailReport guardrails,
                            String provider, String model, long latencyMs, Object output, String actor, String evalRunId) {
        public static Builder builder() {
            return new Builder();
        }
    }

    /** Fluent builder so call sites only set what they have. */
    public static final class Builder {
        private String ticketId, runType, status, provider, model, actor, evalRunId;
        private List<String> retrievedDocIds, blockedDocIds;
        private List<?> toolCalls;
        private GuardrailReport guardrails;
        private long latencyMs;
        private Object output;

        public Builder ticketId(String v) { this.ticketId = v; return this; }
        public Builder runType(String v) { this.runType = v; return this; }
        public Builder status(String v) { this.status = v; return this; }
        public Builder retrievedDocIds(List<String> v) { this.retrievedDocIds = v; return this; }
        public Builder blockedDocIds(List<String> v) { this.blockedDocIds = v; return this; }
        public Builder toolCalls(List<?> v) { this.toolCalls = v; return this; }
        public Builder guardrails(GuardrailReport v) { this.guardrails = v; return this; }
        public Builder provider(String v) { this.provider = v; return this; }
        public Builder model(String v) { this.model = v; return this; }
        public Builder latencyMs(long v) { this.latencyMs = v; return this; }
        public Builder output(Object v) { this.output = v; return this; }
        public Builder actor(String v) { this.actor = v; return this; }
        public Builder evalRunId(String v) { this.evalRunId = v; return this; }

        public TraceData build() {
            return new TraceData(ticketId, runType, status, retrievedDocIds, blockedDocIds, toolCalls, guardrails,
                    provider, model, latencyMs, output, actor, evalRunId);
        }
    }

    public AgentTraceEntity record(TraceData d) {
        AgentTraceEntity t = new AgentTraceEntity();
        t.setRunId(Ids.newId("run"));
        t.setTicketId(d.ticketId());
        t.setRunType(d.runType());
        t.setStatus(d.status());
        t.setRetrievedDocIds(new ArrayList<>(d.retrievedDocIds() == null ? List.of() : d.retrievedDocIds()));
        t.setBlockedDocIds(new ArrayList<>(d.blockedDocIds() == null ? List.of() : d.blockedDocIds()));
        t.setToolCallsJson(Json.write(d.toolCalls() == null ? List.of() : d.toolCalls()));
        GuardrailReport g = d.guardrails() == null ? GuardrailReport.empty() : d.guardrails();
        t.setGuardrailResultsJson(Json.write(g.findings()));
        t.setGuardrailStatus(g.status());
        t.setModelProvider(d.provider());
        t.setModelName(d.model());
        t.setPromptVersion(PROMPT_VERSION);
        t.setLatencyMs(d.latencyMs());
        t.setOutputJson(Json.write(d.output()));
        t.setActor(d.actor());
        t.setEvalRunId(d.evalRunId());
        t.setCreatedAt(Instant.now());
        return repo.save(t);
    }

    public AgentTraceEntity get(String runId) {
        return repo.findById(runId).orElseThrow(() -> ApiException.notFound("Trace", runId));
    }

    public List<AgentTraceEntity> forTicket(String ticketId) {
        return repo.findByTicketIdAndEvalRunIdIsNullOrderByCreatedAtDesc(ticketId);
    }

    public static Map<String, Object> view(AgentTraceEntity t) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("run_id", t.getRunId());
        m.put("ticket_id", t.getTicketId());
        m.put("run_type", t.getRunType());
        m.put("status", t.getStatus());
        m.put("retrieved_doc_ids", t.getRetrievedDocIds());
        m.put("blocked_doc_ids", t.getBlockedDocIds());
        m.put("tool_calls", Json.tree(t.getToolCallsJson()));
        m.put("guardrail_status", t.getGuardrailStatus());
        m.put("guardrail_results", Json.tree(t.getGuardrailResultsJson()));
        m.put("model_provider", t.getModelProvider());
        m.put("model_name", t.getModelName());
        m.put("prompt_version", t.getPromptVersion());
        m.put("latency_ms", t.getLatencyMs());
        m.put("output", Json.tree(t.getOutputJson()));
        m.put("actor", t.getActor());
        m.put("eval_run_id", t.getEvalRunId());
        m.put("created_at", t.getCreatedAt());
        return m;
    }
}
