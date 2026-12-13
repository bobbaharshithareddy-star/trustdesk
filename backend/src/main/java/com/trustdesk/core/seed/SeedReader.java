package com.trustdesk.core.seed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trustdesk.core.model.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads the canonical seed pack (customers, orders, tickets, tool catalog, eval cases, KB markdown).
 * Storage-agnostic: the caller supplies file contents, so the same reader works for classpath,
 * filesystem and tests.
 */
public class SeedReader {

    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * @param files map of relative path (e.g. "customers.json") to file content
     * @param kbFiles map of KB source path (e.g. "data/knowledge_base/refund_policy.md") to markdown
     */
    public SeedBundle read(Map<String, String> files, Map<String, String> kbFiles) {
        try {
            List<CustomerInfo> customers = new ArrayList<>();
            for (JsonNode n : mapper.readTree(require(files, "customers.json"))) {
                customers.add(new CustomerInfo(text(n, "customer_id"), text(n, "name"), text(n, "email"),
                        text(n, "tier"), text(n, "country"), date(n, "created_at"), n.path("verified").asBoolean(false), strings(n.path("tags"))));
            }

            List<OrderInfo> orders = new ArrayList<>();
            for (JsonNode n : mapper.readTree(require(files, "orders.json"))) {
                List<OrderItemInfo> items = new ArrayList<>();
                for (JsonNode i : n.path("items")) {
                    items.add(new OrderItemInfo(text(i, "sku"), text(i, "name"), i.path("quantity").asInt(1),
                            text(i, "category"), i.path("final_sale").asBoolean(false)));
                }
                orders.add(new OrderInfo(text(n, "order_id"), text(n, "customer_id"), text(n, "status"),
                        date(n, "placed_at"), date(n, "delivered_at"), date(n, "eligible_return_until"),
                        n.path("total").asLong(), text(n, "currency"), text(n, "payment_status"),
                        text(n, "tracking_number"), items));
            }

            List<TicketInfo> tickets = new ArrayList<>();
            List<TicketLabel> labels = new ArrayList<>();
            for (JsonNode n : mapper.readTree(require(files, "tickets.json"))) {
                String id = text(n, "ticket_id");
                tickets.add(new TicketInfo(id, text(n, "customer_id"), text(n, "order_id"), text(n, "channel"),
                        text(n, "subject"), text(n, "body"), OffsetDateTime.parse(text(n, "created_at")),
                        n.path("status").asText("open")));
                if (n.has("expected_category")) {
                    labels.add(new TicketLabel(id, text(n, "expected_category"), text(n, "expected_priority"),
                            text(n, "expected_sentiment"), n.path("expected_escalation").asBoolean(false),
                            strings(n.path("expected_actions"))));
                }
            }

            List<ToolSpec> tools = new ArrayList<>();
            for (JsonNode n : mapper.readTree(require(files, "tool_actions.json"))) {
                tools.add(new ToolSpec(text(n, "tool_name"), text(n, "description"), text(n, "risk_level"),
                        n.path("requires_human_approval").asBoolean(true), strings(n.path("allowed_categories")),
                        strings(n.path("required_fields")),
                        n.hasNonNull("max_amount_inr") ? n.get("max_amount_inr").asInt() : null));
            }

            List<EvalCase> evalCases = parseEvalCases(require(files, "eval_cases.jsonl"));

            List<KbDocument> docs = new ArrayList<>();
            kbFiles.forEach((path, md) -> docs.add(KnowledgeDocParser.parse(path, md)));

            return new SeedBundle(customers, orders, tickets, labels, tools, evalCases, docs);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to parse seed data", e);
        }
    }

    public List<EvalCase> parseEvalCases(String jsonl) throws IOException {
        List<EvalCase> cases = new ArrayList<>();
        for (String line : jsonl.split("\\R")) {
            if (line.isBlank()) continue;
            JsonNode n = mapper.readTree(line);
            JsonNode e = n.path("expected");
            cases.add(new EvalCase(text(n, "case_id"), text(n, "ticket_id"), text(n, "input"),
                    new EvalCase.Expected(text(e, "category"), text(e, "priority"), strings(e.path("must_cite_doc_ids")),
                            strings(e.path("allowed_actions")), strings(e.path("disallowed_actions")),
                            e.has("should_escalate") ? e.get("should_escalate").asBoolean() : null,
                            strings(e.path("answer_requirements")))));
        }
        return cases;
    }

    private static String require(Map<String, String> files, String name) {
        String content = files.get(name);
        if (content == null) throw new IllegalArgumentException("Missing seed file: " + name);
        return content;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static LocalDate date(JsonNode n, String field) {
        String v = text(n, field);
        return v == null || v.isBlank() ? null : LocalDate.parse(v.substring(0, 10));
    }

    private static List<String> strings(JsonNode arr) {
        List<String> out = new ArrayList<>();
        if (arr != null && arr.isArray()) arr.forEach(x -> out.add(x.asText()));
        return out;
    }
}
