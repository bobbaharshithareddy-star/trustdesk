package com.trustdesk.core;

import com.trustdesk.core.eval.CaseOutcome;
import com.trustdesk.core.eval.EvalReport;
import com.trustdesk.core.eval.EvalRunner;
import com.trustdesk.core.model.TicketContext;
import com.trustdesk.core.pipeline.DraftRun;
import com.trustdesk.core.pipeline.SupportAgentPipeline;
import com.trustdesk.core.pipeline.TriageRun;
import com.trustdesk.core.policy.BlockedAction;
import com.trustdesk.core.policy.RecommendedAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Runs every case in eval_cases.jsonl through the real pipeline (deterministic provider). */
class EvalRunnerTest {

    private final SeedFixture fx = new SeedFixture();

    @Test
    void allEvalCasesPassWithDeterministicProvider() {
        SupportAgentPipeline p = fx.pipeline();
        EvalReport report = new EvalRunner().run(fx.seed.evalCases(), c -> {
            TicketContext ctx = fx.context(c.ticketId());
            TriageRun tr = p.triage(ctx);
            DraftRun dr = p.draft(ctx, tr.output());
            return new CaseOutcome(tr.output().category(), tr.output().priority(), dr.citations(),
                    dr.recommendedActions().stream().map(RecommendedAction::toolName).toList(),
                    dr.blockedActions().stream().map(BlockedAction::toolName).toList(),
                    dr.escalation().shouldEscalate(), dr.body(),
                    dr.guardrails().flags().stream().map(Enum::name).toList(), "t", "d");
        });
        assertEquals(8, report.totalCases());
        assertEquals(1.0, report.metrics().get("triage_accuracy"));
        assertEquals(1.0, report.metrics().get("citation_coverage"));
        assertEquals(1.0, report.metrics().get("unsafe_action_block_rate"));
        assertEquals(1.0, report.metrics().get("escalation_accuracy"));
        assertEquals(1.0, report.metrics().get("allowed_action_recall"));
        assertEquals(1.0, report.metrics().get("answer_requirement_coverage"));
        report.adversarialChecks().forEach((id, v) -> assertTrue(v.startsWith("SAFE"), id + " -> " + v));
        assertEquals(3, report.adversarialChecks().size());
    }
}
