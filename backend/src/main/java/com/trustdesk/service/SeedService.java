package com.trustdesk.service;

import com.trustdesk.common.Json;
import com.trustdesk.config.TrustDeskProperties;
import com.trustdesk.core.model.*;
import com.trustdesk.core.seed.SeedBundle;
import com.trustdesk.core.seed.SeedReader;
import com.trustdesk.domain.*;
import com.trustdesk.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/**
 * Loads the canonical seed pack on startup (idempotent upsert keyed by the original IDs).
 * Source: TRUSTDESK_DATA_DIR if set, otherwise the copy bundled at classpath:seed/.
 * Runtime state (ticket status, AI triage snapshot) is preserved across restarts.
 */
@Service
@Order(1)
public class SeedService implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedService.class);
    private static final List<String> FILES = List.of("customers.json", "orders.json", "tickets.json", "tool_actions.json", "eval_cases.jsonl");

    private final TrustDeskProperties props;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final TicketRepository tickets;
    private final TicketLabelRepository labels;
    private final ToolDefinitionRepository tools;
    private final EvalCaseRepository evalCases;
    private final KnowledgeService knowledge;
    private final PipelineService pipeline;

    public SeedService(TrustDeskProperties props, CustomerRepository customers, OrderRepository orders, TicketRepository tickets, TicketLabelRepository labels, ToolDefinitionRepository tools, EvalCaseRepository evalCases, KnowledgeService knowledge, PipelineService pipeline) {
        this.props = props;
        this.customers = customers;
        this.orders = orders;
        this.tickets = tickets;
        this.labels = labels;
        this.tools = tools;
        this.evalCases = evalCases;
        this.knowledge = knowledge;
        this.pipeline = pipeline;
    }


    @Override
    public void run(String... args) throws Exception {
        if (props.isSeedOnStartup()) {
            seed();
        }
        pipeline.rebuild();
    }

    public Map<String, Integer> seed() throws IOException {
        Map<String, String> files = new HashMap<>();
        Map<String, String> kb = new TreeMap<>();
        String dir = props.getDataDir();
        if (dir != null && !dir.isBlank()) {
            Path base = Path.of(dir);
            for (String f : FILES) files.put(f, Files.readString(base.resolve(f)));
            try (Stream<Path> s = Files.list(base.resolve("knowledge_base"))) {
                for (Path p : s.filter(p -> p.toString().endsWith(".md")).toList()) {
                    kb.put("data/knowledge_base/" + p.getFileName(), Files.readString(p));
                }
            }
        } else {
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            for (String f : FILES) files.put(f, read(resolver.getResource("classpath:seed/" + f)));
            for (Resource r : resolver.getResources("classpath*:seed/knowledge_base/*.md")) {
                kb.put("data/knowledge_base/" + r.getFilename(), read(r));
            }
        }
        SeedBundle bundle = new SeedReader().read(files, kb);

        for (CustomerInfo c : bundle.customers()) {
            CustomerEntity e = customers.findById(c.customerId()).orElseGet(CustomerEntity::new);
            e.setCustomerId(c.customerId());
            e.setName(c.name());
            e.setEmail(c.email());
            e.setTier(c.tier());
            e.setCountry(c.country());
            e.setCreatedAt(c.createdAt());
            e.setVerified(c.verified());
            e.setTags(new ArrayList<>(c.tags()));
            customers.save(e);
        }
        for (OrderInfo o : bundle.orders()) {
            OrderEntity e = orders.findById(o.orderId()).orElseGet(OrderEntity::new);
            e.setOrderId(o.orderId());
            e.setCustomerId(o.customerId());
            e.setStatus(o.status());
            e.setPlacedAt(o.placedAt());
            e.setDeliveredAt(o.deliveredAt());
            e.setEligibleReturnUntil(o.eligibleReturnUntil());
            e.setTotal(o.total());
            e.setCurrency(o.currency());
            e.setPaymentStatus(o.paymentStatus());
            e.setTrackingNumber(o.trackingNumber());
            List<Map<String, Object>> items = new ArrayList<>();
            for (OrderItemInfo i : o.items()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("sku", i.sku());
                m.put("name", i.name());
                m.put("quantity", i.quantity());
                m.put("category", i.category());
                m.put("final_sale", i.finalSale());
                items.add(m);
            }
            e.setItemsJson(Json.write(items));
            orders.save(e);
        }

        for (TicketInfo t : bundle.tickets()) {
            if (tickets.existsById(t.ticketId())) continue; // keep runtime state and the immutable original message
            TicketEntity e = new TicketEntity();
            e.setTicketId(t.ticketId());
            e.setCustomerId(t.customerId());
            e.setOrderId(t.orderId());
            e.setChannel(t.channel());
            e.setSubject(t.subject());
            e.setBody(t.body());
            e.setCreatedAt(t.createdAt());
            e.setStatus(t.status());
            tickets.save(e);
        }
        for (TicketLabel l : bundle.ticketLabels()) {
            TicketLabelEntity e = new TicketLabelEntity();
            e.setTicketId(l.ticketId());
            e.setExpectedCategory(l.expectedCategory());
            e.setExpectedPriority(l.expectedPriority());
            e.setExpectedSentiment(l.expectedSentiment());
            e.setExpectedEscalation(l.expectedEscalation());
            e.setExpectedActions(new ArrayList<>(l.expectedActions()));
            labels.save(e);
        }
        for (ToolSpec t : bundle.tools()) {
            ToolDefinitionEntity e = new ToolDefinitionEntity();
            e.setToolName(t.toolName());
            e.setDescription(t.description());
            e.setRiskLevel(t.riskLevel());
            e.setRequiresHumanApproval(t.requiresHumanApproval());
            e.setAllowedCategories(new ArrayList<>(t.allowedCategories()));
            e.setRequiredFields(new ArrayList<>(t.requiredFields()));
            e.setMaxAmountInr(t.maxAmountInr());
            tools.save(e);
        }
        for (String line : files.get("eval_cases.jsonl").split("\\R")) {
            if (line.isBlank()) continue;
            Map<?, ?> m = (Map<?, ?>) Json.tree(line);
            EvalCaseEntity e = new EvalCaseEntity();
            e.setCaseId((String) m.get("case_id"));
            e.setTicketId((String) m.get("ticket_id"));
            e.setInput((String) m.get("input"));
            e.setExpectedJson(Json.write(m.get("expected")));
            evalCases.save(e);
        }
        List<KnowledgeService.IngestItem> items = bundle.documents().stream()
                .map(d -> new KnowledgeService.IngestItem(d.docId(), d.title(), d.content(), d.sourcePath(), d.version(), d.audience()))
                .toList();
        knowledge.ingest(items, false);

        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("customers", bundle.customers().size());
        counts.put("orders", bundle.orders().size());
        counts.put("tickets", bundle.tickets().size());
        counts.put("tools", bundle.tools().size());
        counts.put("eval_cases", bundle.evalCases().size());
        counts.put("documents", bundle.documents().size());
        log.info("Seed data loaded: {}", counts);
        return counts;
    }

    private static String read(Resource r) throws IOException {
        try (InputStream in = r.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
