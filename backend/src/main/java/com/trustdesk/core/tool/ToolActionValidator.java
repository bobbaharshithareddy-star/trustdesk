package com.trustdesk.core.tool;

import com.trustdesk.core.guardrail.GuardrailFlag;
import com.trustdesk.core.model.ToolSpec;

import java.util.*;

/**
 * Enforces the tool catalog (data/tool_actions.json) for every action request, AI-recommended or human-initiated:
 * tool exists, required fields present, ticket category allowed, coupon limit, and guardrail blocks.
 */
public class ToolActionValidator {

    private final Map<String, ToolSpec> catalog;

    public ToolActionValidator(Collection<ToolSpec> tools) {
        Map<String, ToolSpec> m = new LinkedHashMap<>();
        tools.forEach(t -> m.put(t.toolName(), t));
        this.catalog = Collections.unmodifiableMap(m);
    }

    public Optional<ToolSpec> find(String toolName) {
        return Optional.ofNullable(catalog.get(toolName));
    }

    public Collection<ToolSpec> all() {
        return catalog.values();
    }

    public ToolValidationResult validate(String toolName, Map<String, Object> payload, String ticketCategory,
                                         Set<GuardrailFlag> ticketFlags) {
        List<String> errors = new ArrayList<>();
        ToolSpec spec = catalog.get(toolName);
        if (spec == null) {
            return new ToolValidationResult(false, List.of("Unknown tool: " + toolName), null, false);
        }
        Map<String, Object> p = payload == null ? Map.of() : payload;
        for (String field : spec.requiredFields()) {
            Object v = p.get(field);
            if (v == null || v.toString().isBlank()) errors.add("Missing required field: " + field);
        }
        if (ticketCategory == null) {
            errors.add("Ticket must be triaged before requesting tool actions");
        } else if (!spec.allowedCategories().contains(ticketCategory)) {
            errors.add("Tool " + toolName + " is not allowed for category '" + ticketCategory + "' (allowed: " + spec.allowedCategories() + ")");
        }
        if (spec.maxAmountInr() != null && p.get("amount") != null) {
            try {
                double amount = Double.parseDouble(p.get("amount").toString());
                if (amount > spec.maxAmountInr()) {
                    errors.add("Amount " + amount + " exceeds max_amount_inr " + spec.maxAmountInr() + " (manager approval outside the AI flow required)");
                }
            } catch (NumberFormatException e) {
                errors.add("amount must be numeric");
            }
        }
        boolean guardrailBlocked = false;
        Set<GuardrailFlag> flags = ticketFlags == null ? Set.of() : ticketFlags;
        boolean manipulated = flags.contains(GuardrailFlag.PROMPT_INJECTION) || flags.contains(GuardrailFlag.HIDDEN_ACTION_REQUEST)
                || flags.contains(GuardrailFlag.SECRET_EXFILTRATION) || flags.contains(GuardrailFlag.POLICY_BYPASS);
        if (manipulated && !"escalate_to_human".equals(toolName)) {
            errors.add("Guardrail: ticket contains a manipulation attempt " + flags + "; only escalate_to_human is permitted");
            guardrailBlocked = true;
        }
        return new ToolValidationResult(errors.isEmpty(), errors, spec, guardrailBlocked);
    }
}
