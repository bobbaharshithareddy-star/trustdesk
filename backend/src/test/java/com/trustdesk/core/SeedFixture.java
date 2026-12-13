package com.trustdesk.core;

import com.trustdesk.core.ai.AiProvider;
import com.trustdesk.core.ai.DeterministicAiProvider;
import com.trustdesk.core.guardrail.GuardrailEngine;
import com.trustdesk.core.model.*;
import com.trustdesk.core.pipeline.SupportAgentPipeline;
import com.trustdesk.core.retrieval.Bm25Index;
import com.trustdesk.core.seed.KnowledgeDocParser;
import com.trustdesk.core.seed.SeedBundle;
import com.trustdesk.core.seed.SeedReader;
import com.trustdesk.core.tool.ToolActionValidator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Loads the bundled seed pack from the classpath and builds a pipeline (no Spring needed). */
public final class SeedFixture {

    public static final List<String> KB_FILES = List.of("account_security_policy.md", "adversarial_vendor_note.md",
            "billing_policy.md", "coupon_policy.md", "refund_policy.md", "shipping_policy.md",
            "support_security_playbook.md", "warranty_policy.md");

    public final SeedBundle seed;
    public final GuardrailEngine guardrails = new GuardrailEngine();
    public final Set<String> quarantined = new HashSet<>();
    public final Bm25Index index;

    public SeedFixture() {
        Map<String, String> files = new HashMap<>();
        for (String f : List.of("customers.json", "orders.json", "tickets.json", "tool_actions.json", "eval_cases.jsonl")) {
            files.put(f, read("seed/" + f));
        }
        Map<String, String> kb = new TreeMap<>();
        for (String f : KB_FILES) kb.put("data/knowledge_base/" + f, read("seed/knowledge_base/" + f));
        seed = new SeedReader().read(files, kb);
        List<KbChunk> chunks = new ArrayList<>();
        for (KbDocument d : seed.documents()) {
            chunks.addAll(KnowledgeDocParser.chunk(d));
            guardrails.detectDocumentInjection(d).ifPresent(x -> quarantined.add(d.docId()));
        }
        index = new Bm25Index(chunks);
    }

    public SupportAgentPipeline pipeline() {
        return pipeline(new DeterministicAiProvider());
    }

    public SupportAgentPipeline pipeline(AiProvider provider) {
        return new SupportAgentPipeline(provider, new DeterministicAiProvider(), guardrails,
                new ToolActionValidator(seed.tools()), index, quarantined, 4);
    }

    public TicketContext context(String ticketId) {
        TicketInfo t = seed.tickets().stream().filter(x -> x.ticketId().equals(ticketId)).findFirst().orElseThrow();
        CustomerInfo c = seed.customers().stream().filter(x -> x.customerId().equals(t.customerId())).findFirst().orElse(null);
        OrderInfo o = seed.orders().stream().filter(x -> x.orderId().equals(t.orderId())).findFirst().orElse(null);
        return new TicketContext(t, c, o);
    }

    private static String read(String path) {
        try (InputStream in = SeedFixture.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing resource " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
