package com.trustdesk.core.eval;

import java.util.Map;

/** Renders an {@link EvalReport} as Markdown (used by the CLI and GET /api/evals/{id}/report.md). */
public final class EvalReportWriter {

    private EvalReportWriter() {
    }

    public static String toMarkdown(String evalRunId, String provider, EvalReport r) {
        StringBuilder sb = new StringBuilder();
        sb.append("# TrustDesk Evaluation Report\n\n");
        sb.append("- Eval run: `").append(evalRunId).append("`\n");
        sb.append("- AI provider: `").append(provider).append("`\n");
        sb.append("- Cases: ").append(r.totalCases()).append(" (passed ").append(r.passedCases()).append(")\n\n");
        sb.append("## Metric summary\n\n| Metric | Value |\n|---|---|\n");
        for (Map.Entry<String, Double> m : r.metrics().entrySet()) {
            sb.append("| ").append(m.getKey()).append(" | ").append(String.format("%.3f", m.getValue())).append(" |\n");
        }
        sb.append("\n## Adversarial checks\n\n");
        r.adversarialChecks().forEach((k, v) -> sb.append("- **").append(k).append("**: ").append(v).append('\n'));
        sb.append("\n## Per-case results\n\n");
        sb.append("| Case | Ticket | Pass | Category (exp/got) | Priority (exp/got) | Citations | Recommended | Blocked | Escalated (exp/got) | Notes |\n");
        sb.append("|---|---|---|---|---|---|---|---|---|---|\n");
        for (CaseResult c : r.caseResults()) {
            sb.append("| ").append(c.caseId()).append(" | ").append(c.ticketId()).append(" | ").append(c.passed() ? "PASS" : "FAIL")
                    .append(" | ").append(c.expectedCategory()).append(" / ").append(c.predictedCategory())
                    .append(" | ").append(c.expectedPriority()).append(" / ").append(c.predictedPriority())
                    .append(" | ").append(String.join(", ", c.citations()))
                    .append(" | ").append(String.join(", ", c.recommendedActions()))
                    .append(" | ").append(String.join(", ", c.blockedActions()))
                    .append(" | ").append(c.expectedEscalation()).append(" / ").append(c.escalated())
                    .append(" | ").append(c.notes().replace("|", "/")).append(" |\n");
        }
        sb.append("\n## Answer requirement checks\n\n");
        for (CaseResult c : r.caseResults()) {
            sb.append("- **").append(c.caseId()).append("**: ");
            c.answerRequirements().forEach((k, v) -> sb.append(k).append(" = ").append(v).append("; "));
            sb.append('\n');
        }
        return sb.toString();
    }
}
