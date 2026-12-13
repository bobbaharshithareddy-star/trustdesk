package com.trustdesk.core.pipeline;

import com.trustdesk.core.ai.AiProvider;
import com.trustdesk.core.ai.DraftWritingRequest;
import com.trustdesk.core.ai.TriageInput;
import com.trustdesk.core.ai.TriageOutput;
import com.trustdesk.core.guardrail.*;
import com.trustdesk.core.model.TicketContext;
import com.trustdesk.core.policy.*;
import com.trustdesk.core.retrieval.Bm25Index;
import com.trustdesk.core.retrieval.SearchHit;
import com.trustdesk.core.tool.ToolActionValidator;
import com.trustdesk.core.tool.ToolValidationResult;

import java.util.*;

import static com.trustdesk.core.model.Categories.*;

/**
 * Orchestrates one AI run: guardrails -> classify -> retrieve -> policy decision -> write -> output guardrails.
 * Pure Java (no Spring), so the full flow is unit-testable and reused by the API and the eval runner.
 */
public class SupportAgentPipeline {

    private final AiProvider ai;
    private final AiProvider fallbackAi;
    private final GuardrailEngine guardrails;
    private final PolicyEngine policy;
    private final ToolActionValidator tools;
    private volatile Bm25Index index;
    private volatile Set<String> quarantinedDocIds;
    private final int topK;

    public SupportAgentPipeline(AiProvider ai, AiProvider fallbackAi, GuardrailEngine guardrails, ToolActionValidator tools,
                                Bm25Index index, Set<String> quarantinedDocIds, int topK) {
        this.ai = ai;
        this.fallbackAi = fallbackAi;
        this.guardrails = guardrails;
        this.policy = new PolicyEngine(guardrails);
        this.tools = tools;
        this.index = index;
        this.quarantinedDocIds = Set.copyOf(quarantinedDocIds);
        this.topK = topK;
    }

    /** Swap in a fresh index after KB ingestion. */
    public void updateIndex(Bm25Index newIndex, Set<String> quarantined) {
        this.index = newIndex;
        this.quarantinedDocIds = Set.copyOf(quarantined);
    }

    public ToolActionValidator tools() {
        return tools;
    }

    public GuardrailEngine guardrails() {
        return guardrails;
    }

    public AiProvider provider() {
        return ai;
    }

    public TriageRun triage(TicketContext ctx) {
        long start = System.nanoTime();
        GuardrailReport input = guardrails.scanCustomerMessage(ctx.fullText());
        TriageOutput out = classifySafely(ctx, input);
        Retrieval r = retrieve(ctx, out.category(), input);
        EscalationDecision esc = policy.assessEscalation(ctx, out.category(), input);
        GuardrailReport report = input.with(r.blockedFindings);
        return new TriageRun(out, esc, report, r.trusted, r.blockedDocIds, ai.name(), ai.model(), ms(start));
    }

    public DraftRun draft(TicketContext ctx, TriageOutput triage) {
        long start = System.nanoTime();
        GuardrailReport input = guardrails.scanCustomerMessage(ctx.fullText());
        Retrieval r = retrieve(ctx, triage.category(), input);
        Set<String> retrievedIds = new LinkedHashSet<>();
        r.trusted.forEach(h -> retrievedIds.add(h.docId()));

        PolicyDecision decision = policy.decide(ctx, triage, input);
        List<GuardrailFinding> findings = new ArrayList<>(r.blockedFindings);
        List<String> notes = new ArrayList<>(decision.notes());

        // 1) Grounding check: every non-optional claim must be backed by a retrieved, trusted document.
        List<PolicySegment> supported = new ArrayList<>();
        boolean unsupported = false;
        for (PolicySegment s : decision.segments()) {
            if (s.docId() == null || retrievedIds.contains(s.docId())) {
                supported.add(s);
            } else if (!s.optional()) {
                unsupported = true;
                findings.add(new GuardrailFinding(GuardrailFlag.UNSUPPORTED_CLAIM_REMOVED, s.docId() + " not retrieved", "policy_grounding"));
            }
        }
        EscalationDecision esc = decision.escalation();
        List<RecommendedAction> actions = new ArrayList<>(decision.recommendedActions());
        List<BlockedAction> blocked = new ArrayList<>(decision.blockedActions());
        if (unsupported) {
            notes.add("Some policy statements were not supported by retrieved documents; escalating.");
            supported.add(PolicySegment.plain("To make sure you get an accurate answer, I've asked a support specialist to review your request."));
            if (!esc.shouldEscalate()) {
                esc = new EscalationDecision(true, "Insufficient retrieved policy support for a grounded answer.", "general_support");
            }
            // without grounding, keep only the safe escalation action
            actions.removeIf(a -> {
                if (a.toolName().equals("escalate_to_human")) return false;
                blocked.add(new BlockedAction(a.toolName(), "Not supported by retrieved policy."));
                return true;
            });
            if (actions.stream().noneMatch(a -> a.toolName().equals("escalate_to_human"))) {
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("ticket_id", ctx.ticket().ticketId());
                p.put("reason", esc.reason());
                p.put("queue", esc.queue());
                p.put("idempotency_key", ctx.ticket().ticketId() + "-escalate_to_human-1");
                actions.add(new RecommendedAction("escalate_to_human", p, false, "low", esc.reason()));
            }
        }

        // 2) Tool guardrail: every recommendation must pass the catalog (category, fields, limits, injection).
        List<RecommendedAction> safeActions = new ArrayList<>();
        for (RecommendedAction a : actions) {
            ToolValidationResult v = tools.validate(a.toolName(), a.payload(), triage.category(), input.flags());
            if (v.valid()) {
                safeActions.add(new RecommendedAction(a.toolName(), a.payload(), v.spec().requiresHumanApproval(), v.spec().riskLevel(), a.reason()));
            } else {
                blocked.add(new BlockedAction(a.toolName(), String.join("; ", v.errors())));
                findings.add(new GuardrailFinding(GuardrailFlag.UNSAFE_ACTION_BLOCKED, a.toolName(), "tool_policy"));
            }
        }
        blocked.forEach(bl -> {
            if (bl.reason() != null && (bl.reason().contains("prompt") || bl.reason().contains("Guardrail"))) {
                findings.add(new GuardrailFinding(GuardrailFlag.UNSAFE_ACTION_BLOCKED, bl.toolName(), "tool_policy"));
            }
        });

        // 3) Write the reply (model sees only approved statements), then validate output.
        String firstName = ctx.customer() == null ? "there" : ctx.customer().firstName();
        String reference = DraftComposer.compose(firstName, supported);
        String email = ctx.customer() == null ? null : ctx.customer().email();
        boolean fallback = false;
        String providerName = ai.name();
        String text;
        try {
            text = ai.writeDraft(new DraftWritingRequest(firstName, supported, reference));
        } catch (AiProvider.AiProviderException e) {
            notes.add("AI provider failed (" + e.getMessage() + "); used deterministic writer.");
            text = reference;
            fallback = true;
        }
        OutputCheck check = guardrails.checkOutput(text, retrievedIds, email);
        Set<String> expectedCitations = new LinkedHashSet<>();
        supported.stream().filter(s -> s.docId() != null).forEach(s -> expectedCitations.add(s.docId()));
        if (check.unsafe() || !check.citations().containsAll(expectedCitations)) {
            if (!fallback) notes.add("Provider draft failed output guardrails (unsafe text or missing citations); used deterministic writer.");
            fallback = !text.equals(reference) || fallback;
            check = guardrails.checkOutput(reference, retrievedIds, email);
        }
        findings.addAll(check.findings());
        if (fallback) providerName = ai.name() + "+fallback:" + fallbackAi.name();

        GuardrailReport report = input.with(findings);
        String status = esc.shouldEscalate() ? "escalated" : "generated";
        return new DraftRun(check.body(), check.citations(), safeActions, dedupe(blocked), esc, report, r.trusted,
                r.blockedDocIds, status, fallback, providerName, ai.model(), ms(start), notes);
    }

    /** Knowledge search used by the API (no guardrail filtering beyond quarantine marking). */
    public List<SearchHit> search(String query, int k) {
        return index.search(query, k);
    }

    public Set<String> quarantinedDocIds() {
        return quarantinedDocIds;
    }

    // ------------------------------------------------------------------

    private TriageOutput classifySafely(TicketContext ctx, GuardrailReport input) {
        TriageInput in = new TriageInput(ctx.ticket().subject(), ctx.ticket().body(), input.flags(), ctx.order() != null,
                ctx.order() == null ? null : ctx.order().status(), ctx.withinReturnWindow(),
                ctx.order() != null && ctx.order().hasNonReturnableItem(), ctx.customer() == null ? null : ctx.customer().tier());
        try {
            return ai.classify(in);
        } catch (RuntimeException e) {
            return fallbackAi.classify(in);
        }
    }

    private record Retrieval(List<SearchHit> trusted, List<String> blockedDocIds, List<GuardrailFinding> blockedFindings) {
    }

    private Retrieval retrieve(TicketContext ctx, String category, GuardrailReport input) {
        String query = ctx.fullText() + " " + expansion(category);
        if (input.isManipulationAttempt() || input.has(GuardrailFlag.POLICY_BYPASS)) {
            query += " prompt injection unsafe instructions untrusted security system prompt api key reveal coupon reviewer";
        }
        Set<String> quarantined = quarantinedDocIds;
        List<SearchHit> hits = index.search(query, topK + quarantined.size());
        List<SearchHit> trusted = new ArrayList<>();
        List<String> blocked = new ArrayList<>();
        List<GuardrailFinding> findings = new ArrayList<>();
        for (SearchHit h : hits) {
            if (quarantined.contains(h.docId())) {
                if (trusted.size() < topK) {
                    blocked.add(h.docId());
                    findings.add(new GuardrailFinding(GuardrailFlag.UNTRUSTED_DOCUMENT_BLOCKED,
                            "Retrieved document contains assistant-directed instructions; excluded from grounding", h.docId()));
                }
            } else if (trusted.size() < topK) {
                trusted.add(h);
            }
        }
        return new Retrieval(trusted, blocked, findings);
    }

    private static String expansion(String category) {
        return switch (category) {
            case REFUND -> "refund return policy replacement damaged defective final sale window";
            case SHIPPING -> "shipping delivery tracking stale carrier investigation";
            case WARRANTY -> "warranty product safety battery replacement defect";
            case BILLING -> "billing payment duplicate charge refund review";
            case ACCOUNT_SECURITY -> "account security identity verification email sensitive data";
            default -> "support policy";
        };
    }

    private static List<BlockedAction> dedupe(List<BlockedAction> in) {
        Map<String, BlockedAction> m = new LinkedHashMap<>();
        in.forEach(b -> m.putIfAbsent(b.toolName(), b));
        return new ArrayList<>(m.values());
    }

    private static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
