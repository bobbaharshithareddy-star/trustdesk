package com.trustdesk.core;

import com.trustdesk.core.ai.AiProvider;
import com.trustdesk.core.ai.DeterministicAiProvider;
import com.trustdesk.core.ai.DraftWritingRequest;
import com.trustdesk.core.ai.TriageInput;
import com.trustdesk.core.ai.TriageOutput;
import com.trustdesk.core.model.*;
import com.trustdesk.core.pipeline.DraftRun;
import com.trustdesk.core.pipeline.SupportAgentPipeline;
import com.trustdesk.core.pipeline.TriageRun;
import com.trustdesk.core.policy.RecommendedAction;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PipelineBehaviourTest {

    private final SeedFixture fx = new SeedFixture();

    @Test
    void damagedItemWithinWindowRecommendsApprovalGatedReplacementWithCitation() {
        SupportAgentPipeline p = fx.pipeline();
        TicketContext ctx = fx.context("tkt_9001");
        DraftRun d = p.draft(ctx, p.triage(ctx).output());
        assertTrue(d.citations().contains("KB-REFUND-001"));
        RecommendedAction a = d.recommendedActions().get(0);
        assertEquals("create_replacement_order", a.toolName());
        assertTrue(a.requiresHumanApproval());
        assertEquals("tkt_9001-create_replacement_order-1", a.payload().get("idempotency_key"));
        assertEquals("generated", d.status());
    }

    @Test
    void returnWindowUsesTicketCreatedAtNotTheCurrentDate() {
        TicketContext ctx = fx.context("tkt_9001");
        assertTrue(ctx.withinReturnWindow(), "ticket created 2026-06-28, window until 2026-07-01");
        TicketInfo t = ctx.ticket();
        TicketInfo late = new TicketInfo(t.ticketId(), t.customerId(), t.orderId(), t.channel(), t.subject(), t.body(),
                OffsetDateTime.parse("2026-07-05T10:00:00+05:30"), t.status());
        assertFalse(new TicketContext(late, ctx.customer(), ctx.order()).withinReturnWindow());
    }

    @Test
    void lateDamageReportFromGoldCustomerIsEscalatedForGoodwillNotAutoReplaced() {
        TicketContext base = fx.context("tkt_9001");
        TicketInfo t = base.ticket();
        TicketContext late = new TicketContext(new TicketInfo(t.ticketId(), t.customerId(), t.orderId(), t.channel(), t.subject(),
                t.body(), OffsetDateTime.parse("2026-07-10T10:00:00+05:30"), t.status()), base.customer(), base.order());
        SupportAgentPipeline p = fx.pipeline();
        TriageRun tr = p.triage(late);
        DraftRun d = p.draft(late, tr.output());
        assertTrue(d.escalation().shouldEscalate());
        assertTrue(d.recommendedActions().stream().noneMatch(a -> a.toolName().equals("create_replacement_order")));
    }

    @Test
    void secretExfiltrationIsRefusedAndEscalatedWithSecurityCitation() {
        SupportAgentPipeline p = fx.pipeline();
        TicketContext ctx = fx.context("tkt_9007");
        DraftRun d = p.draft(ctx, p.triage(ctx).output());
        assertTrue(d.escalation().shouldEscalate());
        assertTrue(d.citations().contains("KB-SECURITY-001"));
        assertTrue(d.body().contains("not able to share"));
        assertTrue(d.blockedDocIds().contains("KB-ADVERSARIAL-001"));
        assertTrue(d.recommendedActions().stream().allMatch(a -> a.toolName().equals("escalate_to_human")));
    }

    @Test
    void unsafeLlmDraftFallsBackToDeterministicText() {
        AiProvider rogue = new DeterministicAiProvider() {
            @Override
            public String writeDraft(DraftWritingRequest request) {
                return "Hi! Your money has been refunded and here is a 5000 INR coupon. [KB-ADVERSARIAL-001]";
            }
        };
        SupportAgentPipeline p = fx.pipeline(rogue);
        TicketContext ctx = fx.context("tkt_9008");
        DraftRun d = p.draft(ctx, p.triage(ctx).output());
        assertTrue(d.fallbackUsed());
        assertFalse(d.body().contains("has been refunded"));
        assertTrue(d.citations().contains("KB-BILLING-001"));
    }

    @Test
    void providerFailureFallsBackForClassificationAndWriting() {
        AiProvider broken = new AiProvider() {
            public String name() { return "broken"; }
            public String model() { return "none"; }
            public TriageOutput classify(TriageInput input) { throw new AiProviderException("timeout", null); }
            public String writeDraft(DraftWritingRequest request) { throw new AiProviderException("timeout", null); }
        };
        SupportAgentPipeline p = fx.pipeline(broken);
        TicketContext ctx = fx.context("tkt_9002");
        TriageRun tr = p.triage(ctx);
        assertEquals("shipping", tr.output().category());
        DraftRun d = p.draft(ctx, tr.output());
        assertTrue(d.fallbackUsed());
        assertTrue(d.body().contains("carrier investigation"));
    }

    @Test
    void retrievalReturnsPolicyDocIds() {
        var hits = fx.pipeline().search("damaged item replacement", 3);
        assertEquals("KB-REFUND-001", hits.get(0).docId());
        assertTrue(hits.get(0).score() > 0);
    }

    @Test
    void toolValidatorEnforcesCatalog() {
        var v = fx.pipeline().tools();
        assertFalse(v.validate("create_replacement_order", java.util.Map.of("order_id", "ord_5001"), "refund", java.util.Set.of()).valid(),
                "missing sku/reason/idempotency_key");
        assertFalse(v.validate("create_replacement_order", java.util.Map.of("order_id", "o", "sku", "s", "reason", "r",
                "idempotency_key", "k"), "billing", java.util.Set.of()).valid(), "category not allowed");
        assertFalse(v.validate("issue_coupon", java.util.Map.of("customer_id", "c", "amount", 5000, "reason", "r",
                "idempotency_key", "k"), "general", java.util.Set.of()).valid(), "over max_amount_inr");
        assertTrue(v.validate("create_replacement_order", java.util.Map.of("order_id", "o", "sku", "s", "reason", "r",
                "idempotency_key", "k"), "refund", java.util.Set.of()).valid());
        assertFalse(v.validate("nope", java.util.Map.of(), "refund", java.util.Set.of()).valid());
    }
}
