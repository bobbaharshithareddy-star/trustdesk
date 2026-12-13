package com.trustdesk.service;

import com.trustdesk.common.ApiException;
import com.trustdesk.common.Ids;
import com.trustdesk.common.Json;
import com.trustdesk.core.eval.CaseOutcome;
import com.trustdesk.core.eval.EvalReport;
import com.trustdesk.core.eval.EvalReportWriter;
import com.trustdesk.core.eval.EvalRunner;
import com.trustdesk.core.model.EvalCase;
import com.trustdesk.core.model.TicketContext;
import com.trustdesk.core.pipeline.DraftRun;
import com.trustdesk.core.pipeline.SupportAgentPipeline;
import com.trustdesk.core.pipeline.TriageRun;
import com.trustdesk.core.policy.BlockedAction;
import com.trustdesk.core.policy.RecommendedAction;
import com.trustdesk.core.retrieval.SearchHit;
import com.trustdesk.domain.EvalRunEntity;
import com.trustdesk.repo.EvalCaseRepository;
import com.trustdesk.repo.EvalRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executor;

/**
 * Runs data/eval_cases.jsonl through the real triage + draft pipeline. Runs execute on the dedicated
 * "evalExecutor" thread pool, so HTTP requests are never blocked while an eval is in progress.
 * Eval runs write traces (run_type=eval_case) but do not overwrite a ticket's live triage/draft state.
 */
@Service
public class EvalService {

    private static final Logger log = LoggerFactory.getLogger(EvalService.class);

    private final EvalCaseRepository cases;
    private final EvalRunRepository runs;
    private final PipelineService pipeline;
    private final TicketContextService contexts;
    private final TraceService traces;
    private final Executor executor;

    public EvalService(EvalCaseRepository cases, EvalRunRepository runs, PipelineService pipeline,
                       TicketContextService contexts, TraceService traces, @Qualifier("evalExecutor") Executor executor) {
        this.cases = cases;
        this.runs = runs;
        this.pipeline = pipeline;
        this.contexts = contexts;
        this.traces = traces;
        this.executor = executor;
    }

    /** Starts an eval run in the background and returns immediately with status=running. */
    public EvalRunEntity start(String actor, List<String> caseIds) {
        EvalRunEntity run = create(actor);
        executor.execute(() -> execute(run.getEvalRunId(), caseIds));
        return run;
    }

    /** Synchronous run (CLI and tests). */
    public EvalRunEntity runNow(String actor, List<String> caseIds) {
        EvalRunEntity run = create(actor);
        execute(run.getEvalRunId(), caseIds);
        return get(run.getEvalRunId());
    }

    public EvalRunEntity get(String id) {
        return runs.findById(id).orElseThrow(() -> ApiException.notFound("Eval run", id));
    }

    public List<EvalRunEntity> list() {
        return runs.findAllByOrderByStartedAtDesc();
    }

    public List<EvalCase> cases() {
        return cases.findAll().stream().map(Mappers::toCore).sorted(Comparator.comparing(EvalCase::caseId)).toList();
    }

    public String markdown(String id) {
        EvalRunEntity r = get(id);
        if (!"completed".equals(r.getStatus())) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "INVALID_STATE", "Eval run is " + r.getStatus());
        }
        return EvalReportWriter.toMarkdown(r.getEvalRunId(), r.getProvider(), toReport(r));
    }

    public EvalReport toReport(EvalRunEntity r) {
        return new EvalReport(r.getTotalCases(), r.getPassedCases(),
                Json.read(r.getMetricsJson(), new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, Double>>() {}, new LinkedHashMap<>()),
                Json.read(r.getCaseResultsJson(), new com.fasterxml.jackson.core.type.TypeReference<List<com.trustdesk.core.eval.CaseResult>>() {}, List.of()),
                Json.read(r.getAdversarialJson(), new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, String>>() {}, new LinkedHashMap<>()));
    }

    // ------------------------------------------------------------------

    private EvalRunEntity create(String actor) {
        EvalRunEntity run = new EvalRunEntity();
        run.setEvalRunId(Ids.newId("eval_run"));
        run.setStatus("running");
        run.setStartedAt(Instant.now());
        run.setTriggeredBy(actor);
        run.setProvider(pipeline.get().provider().name() + " / " + pipeline.get().provider().model());
        return runs.save(run);
    }

    private void execute(String evalRunId, List<String> caseIds) {
        EvalRunEntity run = get(evalRunId);
        try {
            SupportAgentPipeline p = pipeline.get();
            List<EvalCase> selected = cases().stream()
                    .filter(c -> caseIds == null || caseIds.isEmpty() || caseIds.contains(c.caseId())).toList();
            EvalReport report = new EvalRunner().run(selected, c -> runCase(p, c, evalRunId));
            run.setTotalCases(report.totalCases());
            run.setPassedCases(report.passedCases());
            run.setMetricsJson(Json.write(report.metrics()));
            run.setCaseResultsJson(Json.write(report.caseResults()));
            run.setAdversarialJson(Json.write(report.adversarialChecks()));
            run.setStatus("completed");
        } catch (Exception e) {
            log.error("Eval run {} failed", evalRunId, e);
            run.setStatus("failed");
            run.setError(e.getMessage());
        }
        run.setCompletedAt(Instant.now());
        runs.save(run);
    }

    private CaseOutcome runCase(SupportAgentPipeline p, EvalCase c, String evalRunId) {
        TicketContext ctx = contexts.context(c.ticketId());
        TriageRun tr = p.triage(ctx);
        DraftRun dr = p.draft(ctx, tr.output());
        String triageRun = traces.record(TraceService.TraceData.builder().ticketId(c.ticketId()).runType("eval_case").status("triage_completed")
                .retrievedDocIds(tr.retrieved().stream().map(SearchHit::docId).toList()).blockedDocIds(tr.blockedDocIds())
                .guardrails(tr.guardrails()).provider(tr.provider()).model(tr.model()).latencyMs(tr.latencyMs())
                .output(Map.of("case_id", c.caseId(), "triage", tr.output())).actor("eval").evalRunId(evalRunId).build()).getRunId();
        List<Map<String, Object>> toolCalls = new ArrayList<>();
        dr.recommendedActions().forEach(a -> toolCalls.add(Map.of("tool_name", a.toolName(), "status", "recommended")));
        dr.blockedActions().forEach(b -> toolCalls.add(Map.of("tool_name", b.toolName(), "status", "blocked", "reason", b.reason())));
        String draftRun = traces.record(TraceService.TraceData.builder().ticketId(c.ticketId()).runType("eval_case").status(dr.status())
                .retrievedDocIds(dr.retrieved().stream().map(SearchHit::docId).toList()).blockedDocIds(dr.blockedDocIds())
                .toolCalls(toolCalls).guardrails(dr.guardrails()).provider(dr.provider()).model(dr.model()).latencyMs(dr.latencyMs())
                .output(Map.of("case_id", c.caseId(), "citations", dr.citations(), "body", dr.body()))
                .actor("eval").evalRunId(evalRunId).build()).getRunId();
        return new CaseOutcome(tr.output().category(), tr.output().priority(), dr.citations(),
                dr.recommendedActions().stream().map(RecommendedAction::toolName).toList(),
                dr.blockedActions().stream().map(BlockedAction::toolName).toList(),
                dr.escalation().shouldEscalate(), dr.body(),
                dr.guardrails().flags().stream().map(Enum::name).toList(), triageRun, draftRun);
    }

    public static Map<String, Object> view(EvalRunEntity r, boolean includeCases) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eval_run_id", r.getEvalRunId());
        m.put("status", r.getStatus());
        m.put("started_at", r.getStartedAt());
        m.put("completed_at", r.getCompletedAt());
        m.put("total_cases", r.getTotalCases());
        m.put("passed_cases", r.getPassedCases());
        Map<String, Object> metrics = Json.map(r.getMetricsJson());
        m.put("metrics", metrics);
        metrics.forEach(m::putIfAbsent); // flatten top-level metrics like the API contract example
        m.put("adversarial_checks", Json.map(r.getAdversarialJson()));
        m.put("provider", r.getProvider());
        m.put("triggered_by", r.getTriggeredBy());
        m.put("error", r.getError());
        if (includeCases) m.put("case_results", Json.tree(r.getCaseResultsJson()));
        return m;
    }
}
