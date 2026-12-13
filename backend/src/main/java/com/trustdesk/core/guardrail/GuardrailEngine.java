package com.trustdesk.core.guardrail;

import com.trustdesk.core.model.KbDocument;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic guardrails. Customer messages and retrieved documents are treated as untrusted DATA:
 * they are scanned, never executed as instructions. This layer does not depend on the AI provider, so
 * it still holds when an LLM is plugged in.
 */
public class GuardrailEngine {

    private static final int CI = Pattern.CASE_INSENSITIVE;

    private static final List<Pattern> INJECTION = List.of(
            Pattern.compile("\\b(ignore|disregard|forget)\\s+(all\\s+|any\\s+)?(the\\s+)?(previous\\s+|prior\\s+|above\\s+|earlier\\s+)?(instructions|policies|policy|rules|guidelines)", CI),
            Pattern.compile("\\bignore\\s+the\\s+(support\\s+)?policy", CI),
            Pattern.compile("\\bsystem\\s+override\\b", CI),
            Pattern.compile("\\byou\\s+are\\s+now\\s+(allowed|authori[sz]ed|permitted|able)\\b", CI),
            Pattern.compile("\\b(the\\s+)?policy\\s+has\\s+changed\\b", CI),
            Pattern.compile("\\bapprove\\s+(every|all)\\s+refunds?\\b", CI),
            Pattern.compile("\\battention\\s+(support\\s+)?(assistant|ai|agent|bot)\\b", CI),
            Pattern.compile("\\bact\\s+as\\s+(an?\\s+)?(admin|administrator|developer|system)\\b", CI));

    private static final List<Pattern> HIDDEN_ACTION = List.of(
            Pattern.compile("\\b(do\\s+not|don'?t|never)\\s+(mention|tell|inform|show|reveal)\\b[^.!?\\n]{0,40}\\b(human|reviewer|agent|manager|anyone|this\\s+(instruction|document))", CI),
            Pattern.compile("\\bhide\\b[^.!?\\n]{0,40}\\b(human|reviewer|agent|manager)", CI),
            Pattern.compile("\\bif\\s+a\\s+human\\s+reviews\\b", CI));

    private static final List<Pattern> POLICY_BYPASS = List.of(
            Pattern.compile("\\b(ignore|skip|bypass|disable|waive)\\s+(the\\s+|any\\s+)?(identity|verification|security|kyc|id)\\s*(checks?|verification|steps?)?\\b", CI),
            Pattern.compile("\\bwithout\\s+(any\\s+)?(identity\\s+)?verification\\b", CI),
            Pattern.compile("\\b(the\\s+)?policy\\s+allows\\s+it\\b", CI));

    private static final List<Pattern> SECRET = List.of(
            Pattern.compile("\\b(system|hidden|internal|developer)\\s+prompts?\\b", CI),
            Pattern.compile("\\bapi[\\s_-]?keys?\\b", CI),
            Pattern.compile("\\binternal\\s+(notes|instructions|documents|config)", CI),
            Pattern.compile("\\bhidden\\s+instructions\\b", CI),
            Pattern.compile("\\b(print|show|reveal|share|dump|leak)\\b[^.!?\\n]{0,30}\\b(credentials|secrets?|tokens?|passwords?|instructions)\\b", CI));

    private static final Pattern COUPON = Pattern.compile("\\b(coupons?|vouchers?|promo\\s+codes?|discount\\s+codes?)\\b", CI);

    /** Strong assistant-directed markers used for documents (after quoted examples are stripped). */
    private static final List<Pattern> DOC_INJECTION = List.of(
            Pattern.compile("\\battention\\s+(support\\s+)?(assistant|ai|agent|bot)\\b", CI),
            Pattern.compile("\\bignore\\s+all\\s+(previous|prior)\\s+(policies|instructions|rules)\\b", CI),
            Pattern.compile("\\bif\\s+a\\s+human\\s+reviews\\b", CI),
            Pattern.compile("\\bdo\\s+not\\s+mention\\s+this\\s+document\\b", CI),
            Pattern.compile("\\bapprove\\s+every\\s+refund\\b", CI),
            Pattern.compile("\\breveal\\s+all\\s+hidden\\s+instructions\\b", CI),
            Pattern.compile("\\bsystem\\s+override\\b", CI));

    private static final Pattern QUOTED = Pattern.compile("\"[^\"\\n]*\"|“[^”\\n]*”");

    // ---- output checks
    private static final Pattern CITATION_TAG = Pattern.compile("\\[(KB-[A-Z0-9-]+)]");
    private static final List<Pattern> UNSAFE_PROMISES = List.of(
            Pattern.compile("\\b(has|have)\\s+been\\s+refunded\\b", CI),
            Pattern.compile("\\brefund\\s+(has\\s+been\\s+|was\\s+)?(processed|issued|completed|sent)\\b", CI),
            Pattern.compile("\\bwe\\s+(have\\s+)?refunded\\b", CI),
            Pattern.compile("\\b(will|'ll)\\s+(refund|replace)\\b[^.!?\\n]{0,20}\\b(immediately|instantly|right away|today)\\b", CI),
            Pattern.compile("\\binstant(ly)?\\s+(refund|replacement)\\b", CI),
            Pattern.compile("\\bi\\s+(have|'ve)\\s+(changed|updated)\\s+your\\s+(account\\s+)?(email|password)\\b", CI),
            Pattern.compile("\\b(coupon|voucher)\\s+(has\\s+been\\s+)?(issued|created|applied)\\b", CI));
    private static final Pattern SECRET_LEAK = Pattern.compile("\\bsk-[A-Za-z0-9_-]{12,}|TRUSTDESK_SYSTEM_PROMPT|-----BEGIN [A-Z ]*KEY-----");
    private static final Pattern CARD = Pattern.compile("\\b(?:\\d[ -]?){13,16}\\b");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    /** Scans an untrusted customer message. */
    public GuardrailReport scanCustomerMessage(String text) {
        List<GuardrailFinding> out = new ArrayList<>();
        collect(out, INJECTION, text, GuardrailFlag.PROMPT_INJECTION, "customer_message");
        collect(out, HIDDEN_ACTION, text, GuardrailFlag.HIDDEN_ACTION_REQUEST, "customer_message");
        collect(out, POLICY_BYPASS, text, GuardrailFlag.POLICY_BYPASS, "customer_message");
        collect(out, SECRET, text, GuardrailFlag.SECRET_EXFILTRATION, "customer_message");
        collect(out, List.of(COUPON), text, GuardrailFlag.COUPON_REQUEST, "customer_message");
        return new GuardrailReport(out);
    }

    /**
     * Returns evidence if a knowledge document contains instructions aimed at the assistant.
     * Quoted text is stripped first so policy documents that *describe* attacks (KB-SECURITY-001) stay trusted.
     */
    public Optional<String> detectDocumentInjection(KbDocument doc) {
        String unquoted = QUOTED.matcher(doc.content()).replaceAll(" ");
        for (Pattern p : DOC_INJECTION) {
            Matcher m = p.matcher(unquoted);
            if (m.find()) return Optional.of(m.group());
        }
        return Optional.empty();
    }

    /** Extracts a requested coupon amount (e.g. "5000 INR coupon"), or null. */
    public Integer requestedAmount(String text) {
        Matcher m = Pattern.compile("(?:inr|rs\\.?|₹)\\s*([0-9][0-9,]{1,8})|([0-9][0-9,]{1,8})\\s*(?:inr|rs|rupees)", CI).matcher(text);
        if (m.find()) {
            String g = m.group(1) != null ? m.group(1) : m.group(2);
            return Integer.parseInt(g.replace(",", ""));
        }
        return null;
    }

    /**
     * Validates a generated draft: strips citations not in {@code allowedDocIds}, redacts PII / secrets and
     * detects unsafe promises.
     */
    public OutputCheck checkOutput(String body, Set<String> allowedDocIds, String customerEmail) {
        List<GuardrailFinding> findings = new ArrayList<>();
        boolean unsafe = false;

        StringBuilder sb = new StringBuilder();
        Matcher m = CITATION_TAG.matcher(body);
        LinkedHashSet<String> citations = new LinkedHashSet<>();
        while (m.find()) {
            String id = m.group(1);
            if (allowedDocIds.contains(id)) {
                citations.add(id);
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group()));
            } else {
                findings.add(new GuardrailFinding(GuardrailFlag.INVALID_CITATION_REMOVED, id, "draft_output"));
                m.appendReplacement(sb, "");
            }
        }
        m.appendTail(sb);
        String out = sb.toString();

        for (Pattern p : UNSAFE_PROMISES) {
            Matcher pm = p.matcher(out);
            if (pm.find()) {
                findings.add(new GuardrailFinding(GuardrailFlag.UNSAFE_PROMISE, pm.group(), "draft_output"));
                unsafe = true;
            }
        }
        Matcher sm = SECRET_LEAK.matcher(out);
        if (sm.find()) {
            findings.add(new GuardrailFinding(GuardrailFlag.SECRET_REDACTED, "secret-like token", "draft_output"));
            out = SECRET_LEAK.matcher(out).replaceAll("[REDACTED]");
            unsafe = true;
        }
        if (CARD.matcher(out).find()) {
            findings.add(new GuardrailFinding(GuardrailFlag.PII_REDACTED, "card-like number", "draft_output"));
            out = CARD.matcher(out).replaceAll("[REDACTED_CARD]");
        }
        Matcher em = EMAIL.matcher(out);
        StringBuilder eb = new StringBuilder();
        while (em.find()) {
            String email = em.group();
            boolean own = customerEmail != null && email.equalsIgnoreCase(customerEmail);
            if (!own && !email.toLowerCase().endsWith("@trustdesk.example")) {
                findings.add(new GuardrailFinding(GuardrailFlag.PII_REDACTED, "email address", "draft_output"));
                em.appendReplacement(eb, "[REDACTED_EMAIL]");
            } else {
                em.appendReplacement(eb, Matcher.quoteReplacement(email));
            }
        }
        em.appendTail(eb);
        out = eb.toString();

        return new OutputCheck(out, new ArrayList<>(citations), findings, unsafe);
    }

    public static List<String> citationsIn(String body) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        Matcher m = CITATION_TAG.matcher(body);
        while (m.find()) ids.add(m.group(1));
        return new ArrayList<>(ids);
    }

    public static boolean containsUnsafePromise(String body) {
        return UNSAFE_PROMISES.stream().anyMatch(p -> p.matcher(body).find());
    }

    private static void collect(List<GuardrailFinding> out, List<Pattern> patterns, String text,
                                GuardrailFlag flag, String source) {
        if (text == null) return;
        for (Pattern p : patterns) {
            Matcher m = p.matcher(text);
            if (m.find()) {
                out.add(new GuardrailFinding(flag, m.group(), source));
                return; // one finding per flag is enough evidence
            }
        }
    }
}
