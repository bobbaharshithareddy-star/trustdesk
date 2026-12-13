package com.trustdesk.core.eval;

import java.util.List;
import java.util.Map;

public record EvalReport(int totalCases, int passedCases, Map<String, Double> metrics, List<CaseResult> caseResults,
                         Map<String, String> adversarialChecks) {
}
