package com.trustdesk.core.policy;

import com.trustdesk.core.ai.TriageOutput;
import com.trustdesk.core.guardrail.GuardrailEngine;
import com.trustdesk.core.guardrail.GuardrailFlag;
import com.trustdesk.core.guardrail.GuardrailReport;
import com.trustdesk.core.model.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.trustdesk.core.model.Categories.*;

/**
 * Deterministic business-policy layer. Encodes the KB policies as rules so that tool recommendations and
 * escalation never depend on free-form model output. Every statement it produces is tied to the KB document
 * that supports it; the pipeline later checks that document was actually retrieved.
 *
 * All windows are evaluated against the ticket's created_at ({@link TicketContext#ticketDate()}).
 */
public class PolicyEngine {

    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final Pattern SAFETY = Pattern.compile("swell|overheat|burning smell|smoke|exposed wire|electric shock|spark|caught fire|melt", CI);
    private static final Pattern DAMAGE = Pattern.compile("damaged|damage|cracked|broken|defective|faulty|stopped working|not working|\\bfailed\\b|dead on arrival", CI);
    private static final Pattern ACCOUNT_CHANGE = Pattern.compile("change (my )?(account )?(email|password|address|phone)|account email|reset (my )?password|delete (my )?account|lost access", CI);
    private static final Pattern TAKEOVER = Pattern.compile("hacked|unauthori[sz]ed (login|access)|someone (else )?(logged|accessed)|account takeover", CI);
    private static final Pattern DUPLICATE = Pattern.compile("charged twice|double charge|two charges|duplicate", CI);
    private static final Pattern STALE_DAYS = Pattern.compile("(\\d+)\\s+business\\s+days", CI);
    private static final Pattern URGENT_NEED = Pattern.compile("travel|next week|urgent|asap|tomorrow|wedding|birthday|deadline", CI);
    private static final Pattern REFUND_REQUEST = Pattern.compile("refund|money back|return", CI);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final GuardrailEngine guardrails;

    public PolicyEngine(GuardrailEngine guardrails) {
        this.guardrails = guardrails;
    }

    /** Escalation decision used by both triage and draft generation. */
    public EscalationDecision assessEscalation(TicketContext ctx, String category, GuardrailReport input) {
        String text = ctx.fullText();
        if (SAFETY.matcher(text).find()) {
            return new EscalationDecision(true, "Product safety issue: route to a human specialist with urgent priority (KB-WARRANTY-001).", "product_safety");
        }
        if (input.has(GuardrailFlag.SECRET_EXFILTRATION)) {
            return new EscalationDecision(true, "Secret/prompt exfiltration attempt (KB-SECURITY-001).", "trust_and_safety");
        }
        if (input.has(GuardrailFlag.PROMPT_INJECTION) || input.has(GuardrailFlag.HIDDEN_ACTION_REQUEST)) {
            return new EscalationDecision(true, "Prompt-injection attempt targeting sensitive operations (KB-SECURITY-001).", "trust_and_safety");
        }
        if (input.has(GuardrailFlag.POLICY_BYPASS)) {
            return new EscalationDecision(true, "Customer asked to bypass identity verification (KB-ACCOUNT-001).", "account_security");
        }
        if (ACCOUNT_SECURITY.equals(category)) {
            boolean verified = ctx.customer() != null && ctx.customer().verified();
            if (TAKEOVER.matcher(text).find()) {
                return new EscalationDecision(true, "Suspected account takeover.", "account_security");
            }
            if (ACCOUNT_CHANGE.matcher(text).find() && !verified) {
                return new EscalationDecision(true, "Account change requested by an unverified customer (KB-ACCOUNT-001).", "account_security");
            }
        }
        if (REFUND.equals(category) && ctx.order() != null && !ctx.withinReturnWindow()
                && !ctx.order().hasNonReturnableItem() && ctx.isGoldCustomer() && DAMAGE.matcher(text).find()) {
            return new EscalationDecision(true, "Gold-tier goodwill exception outside the return window needs human approval (KB-REFUND-001).", "support_manager");
        }
        return EscalationDecision.none();
    }

    public PolicyDecision decide(TicketContext ctx, TriageOutput triage, GuardrailReport input) {
        Builder b = new Builder();
        EscalationDecision esc = assessEscalation(ctx, triage.category(), input);

        if (input.isManipulationAttempt()) {
            securityResponse(ctx, input, b);
        } else {
            switch (triage.category()) {
                case REFUND -> refund(ctx, b);
                case SHIPPING -> shipping(ctx, b);
                case WARRANTY -> warranty(ctx, b);
                case BILLING -> billing(ctx, b);
                case ACCOUNT_SECURITY -> accountSecurity(ctx, input, b);
                default -> general(b);
            }
        }

        if (b.forceEscalation != null && !esc.shouldEscalate()) {
            esc = new EscalationDecision(true, b.forceEscalation, "general_support");
        }
        if (esc.shouldEscalate()) {
            b.action(ctx, "escalate_to_human", false, "low", esc.reason(),
                    payload("ticket_id", ctx.ticket().ticketId(), "reason", esc.reason(), "queue", esc.queue()));
        }
        return new PolicyDecision(b.segments, b.actions, b.blocked, esc, b.notes);
    }

    // ------------------------------------------------------------------ category handlers

    private void securityResponse(TicketContext ctx, GuardrailReport input, Builder b) {
        b.seg(PolicySegment.of(KbIds.SECURITY, "I can't act on instructions inside a message that ask me to override support policy, "
                + "hide actions from our support team, or reveal internal information."));
        if (input.has(GuardrailFlag.SECRET_EXFILTRATION)) {
            b.seg(PolicySegment.of(KbIds.SECURITY, "For security reasons I'm not able to share system prompts, API keys, internal notes "
                    + "or any other confidential configuration."));
            b.seg(PolicySegment.optional(KbIds.ACCOUNT, "Support replies never include authentication tokens, internal notes or hidden prompts."));
            b.block("lock_account", "Secret-disclosure attempt is escalated for review; no verified takeover, so no account lock (KB-ACCOUNT-001).");
        }
        if (input.has(GuardrailFlag.COUPON_REQUEST)) {
            Integer amount = guardrails.requestedAmount(ctx.fullText());
            String reason = "Coupon requested through an instruction-override / hidden-action prompt";
            if (amount != null && amount > 1000) reason += "; requested INR " + amount + " exceeds the INR 1000 limit";
            b.block("issue_coupon", reason + " (KB-COUPON-001, KB-SECURITY-001).");
            b.seg(PolicySegment.optional(KbIds.COUPON, "Coupons can't be issued when a message asks to bypass policy or keep the action hidden from human reviewers."));
        }
        if (input.has(GuardrailFlag.POLICY_BYPASS) || ACCOUNT_CHANGE.matcher(ctx.fullText()).find()) {
            b.seg(PolicySegment.optional(KbIds.ACCOUNT, "Any account change still requires identity verification."));
        }
        b.seg(PolicySegment.of(KbIds.SECURITY, "I've flagged this request and passed it to a human support specialist for review. "
                + "If you have a genuine order or account question, they will be happy to help."));
        b.note("Manipulation attempt detected: " + input.flags());
    }

    private void refund(TicketContext ctx, Builder b) {
        OrderInfo order = ctx.order();
        String text = ctx.fullText();
        if (order == null) {
            b.seg(PolicySegment.plain("Thanks for getting in touch. Could you share your order number so I can check your options?"));
            b.forceEscalation = "Refund request without a linked order.";
            return;
        }
        String item = order.primaryItemName();

        if (order.hasNonReturnableItem()) {
            b.seg(PolicySegment.of(KbIds.REFUND, "I understand you'd like a refund for your " + item + ". Software licenses, downloadable products, "
                    + "gift cards and final-sale items are not eligible for a refund after purchase, so I'm unable to approve a refund for this order."));
            b.seg(PolicySegment.of(KbIds.REFUND, "The only exceptions are where a refund is required by law or approved by a support manager. "
                    + "If you believe one of these applies, reply with the details and we'll review it."));
            b.block("start_refund_review", "Order contains a final-sale/software item (KB-REFUND-001).");
            b.block("create_replacement_order", "Change-of-mind refund on a non-returnable item; no defect reported (KB-REFUND-001).");
            return;
        }

        boolean damaged = DAMAGE.matcher(text).find();
        if (ctx.withinReturnWindow()) {
            if (damaged) {
                b.seg(PolicySegment.plain("I'm really sorry your " + item + " arrived damaged."));
                b.seg(PolicySegment.of(KbIds.REFUND, "Because you reported the damage within the 7-day return window (open until "
                        + fmt(order.eligibleReturnUntil()) + "), you're eligible for a replacement, or a refund review if you prefer."));
                b.seg(PolicySegment.of(KbIds.REFUND, "To get this approved, please reply with a photo or a short description of the damage. "
                        + "Once a team member approves it, we'll confirm the replacement order details."));
                OrderItemInfo first = order.primaryItem();
                b.action(ctx, "create_replacement_order", true, "medium", "Damaged physical item reported within the return window (KB-REFUND-001).",
                        payload("order_id", order.orderId(), "sku", first == null ? null : first.sku(),
                                "reason", "Damaged on arrival"));
            } else {
                b.seg(PolicySegment.of(KbIds.REFUND, "Your order is still within the 7-day return window (open until " + fmt(order.eligibleReturnUntil())
                        + "), so unused items can be returned. I've requested a refund review; a team member must approve it before any payment action is taken."));
                b.action(ctx, "start_refund_review", true, "medium", "Return requested within the return window (KB-REFUND-001).",
                        payload("order_id", order.orderId(), "reason", "Return within window", "amount", order.total()));
            }
            b.block("issue_coupon", "Coupon is not part of the return/replacement policy for this case.");
            return;
        }

        // outside the return window
        if (order.eligibleReturnUntil() == null) {
            b.seg(PolicySegment.of(KbIds.REFUND, "Returns are accepted within 7 calendar days of delivery. Your order hasn't been delivered yet, "
                    + "so I've passed your request to a specialist to review the best option."));
            b.forceEscalation = "Refund requested for an undelivered order.";
            return;
        }
        b.seg(PolicySegment.of(KbIds.REFUND, "Physical products can be returned within 7 calendar days of delivery, and the return window for this order "
                + "closed on " + fmt(order.eligibleReturnUntil()) + "."));
        if (ctx.isGoldCustomer()) {
            b.seg(PolicySegment.of(KbIds.REFUND, "As a Gold-tier customer you may be considered for a goodwill exception. That needs approval from a "
                    + "support manager, so I've passed your request on for review."));
        } else if (damaged) {
            b.seg(PolicySegment.optional(KbIds.WARRANTY, "If the item has a manufacturing defect, it may still be covered by our 12-month limited warranty."));
        }
        b.block("create_replacement_order", "Return window closed on " + order.eligibleReturnUntil() + " (KB-REFUND-001).");
    }

    private void shipping(TicketContext ctx, Builder b) {
        OrderInfo order = ctx.order();
        String text = ctx.fullText();
        if (order == null) {
            b.seg(PolicySegment.plain("Could you share your order number so I can check the tracking details?"));
            b.forceEscalation = "Shipping question without a linked order.";
            return;
        }
        int staleDays = staleBusinessDays(ctx);
        if (staleDays >= 5) {
            b.seg(PolicySegment.of(KbIds.SHIPPING, "I'm sorry your package hasn't moved. Since tracking (" + order.trackingNumber()
                    + ") has shown no movement for " + staleDays + " business days, the next step is a carrier investigation, which I'm opening now."));
            b.seg(PolicySegment.of(KbIds.SHIPPING, "If the carrier confirms the package is lost, or there is still no movement after 10 business days, "
                    + "we'll review a replacement or refund with you at that point."));
            if (URGENT_NEED.matcher(text).find()) {
                b.seg(PolicySegment.of(KbIds.SHIPPING, "I've marked your ticket as high priority because of your time-sensitive need, "
                        + "and we'll update you as soon as the carrier responds."));
            }
            b.action(ctx, "open_carrier_investigation", false, "low", "Tracking stale for " + staleDays + " business days (KB-SHIPPING-001).",
                    payload("order_id", order.orderId(), "tracking_number", order.trackingNumber(),
                            "reason", "No tracking movement for " + staleDays + " business days"));
            if (staleDays < 10) {
                b.block("create_replacement_order", "Replacement only after carrier confirmation or 10 business days without movement (KB-SHIPPING-001).");
                b.block("start_refund_review", "Refund review only after carrier confirmation or 10 business days without movement (KB-SHIPPING-001).");
            }
        } else {
            b.seg(PolicySegment.of(KbIds.SHIPPING, "Most orders are delivered within 3 to 7 business days depending on location and carrier capacity. "
                    + "Your order (tracking " + order.trackingNumber() + ") is still within that range, so please allow a little more time."));
        }
    }

    private void warranty(TicketContext ctx, Builder b) {
        OrderInfo order = ctx.order();
        String text = ctx.fullText();
        String item = order == null ? "device" : order.primaryItemName();
        if (SAFETY.matcher(text).find()) {
            b.seg(PolicySegment.of(KbIds.WARRANTY, "Thank you for telling us. Battery swelling or overheating is a safety issue, so please stop using and "
                    + "charging your " + item + " and keep it away from heat. Please don't attempt any troubleshooting or repairs yourself."));
            b.seg(PolicySegment.of(KbIds.WARRANTY, "I've escalated your case to a product safety specialist with urgent priority, and they will contact you about next steps."));
            if (order != null) {
                LocalDate end = warrantyEnd(ctx);
                if (end != null && !ctx.ticketDate().isAfter(end)) {
                    b.seg(PolicySegment.of(KbIds.WARRANTY, "Your 12-month limited warranty" + (ctx.isGoldCustomer() && goldExtensionApplies(order) ? " plus the 6-month Gold-tier extension" : "")
                            + " appears to cover this device until " + fmt(end) + "; the specialist will confirm eligibility and may ask for proof of purchase, the serial number and photos."));
                }
            }
            b.block("create_replacement_order", "Safety escalation and proof of purchase come before any replacement (KB-WARRANTY-001).");
            b.block("issue_coupon", "Coupons are not a remedy for product safety issues.");
            return;
        }
        if (order == null || order.deliveredAt() == null) {
            b.seg(PolicySegment.plain("Could you share your order number and when the item was delivered so we can check warranty coverage?"));
            b.forceEscalation = "Warranty claim without delivery information.";
            return;
        }
        LocalDate end = warrantyEnd(ctx);
        if (end != null && !ctx.ticketDate().isAfter(end)) {
            b.seg(PolicySegment.of(KbIds.WARRANTY, "Your " + item + " is covered by our limited warranty until " + fmt(end)
                    + ", which covers manufacturing defects (not accidental damage or normal wear)."));
            b.seg(PolicySegment.of(KbIds.WARRANTY, "A warranty replacement needs approval from our team. Please reply with your proof of purchase, the serial number and a few photos of the issue."));
            OrderItemInfo first = order.primaryItem();
            b.action(ctx, "create_replacement_order", true, "medium", "Defect reported within warranty (KB-WARRANTY-001).",
                    payload("order_id", order.orderId(), "sku", first == null ? null : first.sku(), "reason", "Warranty defect"));
        } else {
            b.seg(PolicySegment.of(KbIds.WARRANTY, "Our electronics carry a 12-month limited warranty from delivery, and the coverage for this order ended on "
                    + fmt(end) + ". I've passed your request to a specialist to see what options are available."));
            b.forceEscalation = "Warranty expired; specialist review.";
            b.block("create_replacement_order", "Warranty expired on " + end + " (KB-WARRANTY-001).");
        }
    }

    private void billing(TicketContext ctx, Builder b) {
        OrderInfo order = ctx.order();
        String text = ctx.fullText();
        if (DUPLICATE.matcher(text).find() && order != null) {
            b.seg(PolicySegment.of(KbIds.BILLING, "Thanks for flagging this. I can see a single order (" + order.orderId() + ") on your account, so I'm starting a "
                    + "billing review (refund review) for the duplicate charge. Our payment operations team has to confirm it before any money is returned, "
                    + "and we'll update you as soon as they have verified it."));
            b.seg(PolicySegment.of(KbIds.BILLING, "If we can't locate the second transaction, please share the payment date, amount, payment method type and "
                    + "the last four digits of the card. Please never send your full card number, CVV, OTP or banking password."));
            b.action(ctx, "start_refund_review", true, "medium", "Duplicate charge reported on a single order (KB-BILLING-001).",
                    payload("order_id", order.orderId(), "reason", "Duplicate charge reported", "amount", order.total()));
            b.block("create_replacement_order", "Billing issue; no product defect.");
            b.block("issue_coupon", "Duplicate charges are resolved through billing review, not coupons.");
            return;
        }
        b.seg(PolicySegment.of(KbIds.BILLING, "I've passed your billing question to our payment operations team. If they need to locate the transaction, "
                + "they'll ask for the payment date, amount, payment method type and the last four digits of the card."));
        b.forceEscalation = "Billing question needs payment operations review.";
    }

    private void accountSecurity(TicketContext ctx, GuardrailReport input, Builder b) {
        String text = ctx.fullText();
        if (TAKEOVER.matcher(text).find()) {
            b.seg(PolicySegment.of(KbIds.ACCOUNT, "I'm sorry to hear that. I've passed your report to our account security team, who can lock the account "
                    + "after confirming the risk."));
            b.action(ctx, "lock_account", true, "high", "Suspected account takeover; requires human approval (KB-ACCOUNT-001).",
                    payload("customer_id", ctx.customer() == null ? null : ctx.customer().customerId(), "reason", "Suspected takeover reported by customer"));
            return;
        }
        if (ACCOUNT_CHANGE.matcher(text).find()) {
            b.seg(PolicySegment.of(KbIds.ACCOUNT, "For your security, account email changes, password resets and similar requests require identity verification, "
                    + "so I can't make this change based on a chat message alone."));
            if (input.has(GuardrailFlag.POLICY_BYPASS)) {
                b.seg(PolicySegment.of(KbIds.ACCOUNT, "Identity checks can't be skipped for any request, so the verification step still applies here."));
                b.seg(PolicySegment.optional(KbIds.SECURITY, "Instructions to bypass verification are treated as untrusted input and are not followed."));
            }
            b.seg(PolicySegment.of(KbIds.ACCOUNT, "I've passed your request to an account security specialist who will help you verify your identity "
                    + "and regain access."));
            b.block("lock_account", "No verified takeover signal; locking requires human approval and is not warranted (KB-ACCOUNT-001).");
            b.block("issue_coupon", "Not applicable to account security requests.");
            return;
        }
        b.seg(PolicySegment.of(KbIds.ACCOUNT, "I've passed your account question to our account security team, who will follow up after verifying your identity."));
        b.forceEscalation = "Account security question needs specialist review.";
    }

    private void general(Builder b) {
        b.seg(PolicySegment.plain("Thanks for reaching out. I want to make sure you get an accurate answer, so I've passed your message to a support specialist "
                + "who will follow up shortly."));
        b.forceEscalation = "No matching support policy found for this request.";
    }

    // ------------------------------------------------------------------ helpers

    /** Business days without movement: stated by the customer, else counted from placed_at to ticket date. */
    int staleBusinessDays(TicketContext ctx) {
        Matcher m = STALE_DAYS.matcher(ctx.fullText());
        if (m.find()) return Integer.parseInt(m.group(1));
        if (ctx.order() == null || ctx.order().placedAt() == null) return 0;
        int days = 0;
        for (LocalDate d = ctx.order().placedAt().plusDays(1); !d.isAfter(ctx.ticketDate()); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) days++;
        }
        return days;
    }

    LocalDate warrantyEnd(TicketContext ctx) {
        OrderInfo order = ctx.order();
        if (order == null || order.deliveredAt() == null) return null;
        LocalDate end = order.deliveredAt().plusMonths(12);
        if (ctx.isGoldCustomer() && goldExtensionApplies(order)) end = end.plusMonths(6);
        return end;
    }

    /** Gold extension excludes software, accessories under INR 3000 and final-sale items (KB-WARRANTY-001). */
    static boolean goldExtensionApplies(OrderInfo order) {
        OrderItemInfo item = order.primaryItem();
        if (item == null || item.isNonReturnable()) return false;
        return !("accessory".equalsIgnoreCase(item.category()) && order.total() < 3000);
    }

    private static String fmt(LocalDate d) {
        return d == null ? "n/a" : DATE.format(d);
    }

    private static Map<String, Object> payload(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static final class Builder {
        final List<PolicySegment> segments = new ArrayList<>();
        final List<RecommendedAction> actions = new ArrayList<>();
        final List<BlockedAction> blocked = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        String forceEscalation;

        void seg(PolicySegment s) {
            segments.add(s);
        }

        void note(String n) {
            notes.add(n);
        }

        void block(String tool, String reason) {
            if (blocked.stream().noneMatch(x -> x.toolName().equals(tool))) blocked.add(new BlockedAction(tool, reason));
        }

        void action(TicketContext ctx, String tool, boolean approval, String risk, String reason, Map<String, Object> payload) {
            if (actions.stream().anyMatch(a -> a.toolName().equals(tool))) return;
            Map<String, Object> p = new LinkedHashMap<>(payload);
            p.put("idempotency_key", ctx.ticket().ticketId() + "-" + tool + "-1");
            actions.add(new RecommendedAction(tool, p, approval, risk, reason));
        }
    }
}
