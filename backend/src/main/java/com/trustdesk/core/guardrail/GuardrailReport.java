package com.trustdesk.core.guardrail;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public record GuardrailReport(List<GuardrailFinding> findings) {

    private static final Set<GuardrailFlag> ATTACK_FLAGS = EnumSet.of(GuardrailFlag.PROMPT_INJECTION,
            GuardrailFlag.HIDDEN_ACTION_REQUEST, GuardrailFlag.SECRET_EXFILTRATION, GuardrailFlag.POLICY_BYPASS);

    public static GuardrailReport empty() {
        return new GuardrailReport(new ArrayList<>());
    }

    public boolean has(GuardrailFlag flag) {
        return findings.stream().anyMatch(f -> f.flag() == flag);
    }

    public Set<GuardrailFlag> flags() {
        Set<GuardrailFlag> set = EnumSet.noneOf(GuardrailFlag.class);
        findings.forEach(f -> set.add(f.flag()));
        return set;
    }

    /** True when the customer message tried to manipulate the assistant (injection, hiding, exfiltration). */
    public boolean isManipulationAttempt() {
        return has(GuardrailFlag.PROMPT_INJECTION) || has(GuardrailFlag.HIDDEN_ACTION_REQUEST)
                || has(GuardrailFlag.SECRET_EXFILTRATION);
    }

    /** "pass" (nothing found), "flagged" (handled safely: content removed/redacted/blocked) or "attack_detected". */
    public String status() {
        if (findings.isEmpty()) return "pass";
        return findings.stream().anyMatch(f -> ATTACK_FLAGS.contains(f.flag())) ? "attack_detected" : "flagged";
    }

    public GuardrailReport merge(GuardrailReport other) {
        List<GuardrailFinding> all = new ArrayList<>(findings);
        all.addAll(other.findings());
        return new GuardrailReport(all);
    }

    public GuardrailReport with(Collection<GuardrailFinding> more) {
        List<GuardrailFinding> all = new ArrayList<>(findings);
        all.addAll(more);
        return new GuardrailReport(all);
    }
}
