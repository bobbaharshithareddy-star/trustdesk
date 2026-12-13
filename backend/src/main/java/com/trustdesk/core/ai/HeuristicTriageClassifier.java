package com.trustdesk.core.ai;

import com.trustdesk.core.guardrail.GuardrailFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.trustdesk.core.model.Categories.*;

/**
 * Deterministic keyword/context classifier used as the offline "model". It only uses the ticket text,
 * guardrail flags and order facts (dates evaluated against ticket created_at).
 */
public class HeuristicTriageClassifier {

    private static final int CI = Pattern.CASE_INSENSITIVE;
    static final Pattern SAFETY_RX = Pattern.compile("swell|overheat|burning smell|smoke|exposed wire|electric shock|spark|caught fire|melt", CI);
    static final Pattern ACCOUNT_RX = Pattern.compile("account email|change (my )?(account )?email|password|log ?in|sign ?in|hacked|2fa|two-factor|lost access|account access|delete (my )?account|unauthori[sz]ed (login|access)", CI);
    static final Pattern BILLING_RX = Pattern.compile("charged twice|double charge|two charges|duplicate charge|\\bcharges?\\b|\\bcharged\\b|invoice|billing|debited|payment (failed|issue)", CI);
    static final Pattern DAMAGE_RX = Pattern.compile("damaged|damage|cracked|broken|defective|faulty|stopped working|not working|\\bfailed\\b|dead on arrival|scratched", CI);
    static final Pattern REFUND_RX = Pattern.compile("refund|return|money back|changed my mind|replace", CI);
    static final Pattern WARRANTY_RX = Pattern.compile("warranty|guarantee", CI);
    static final Pattern ARRIVAL_RX = Pattern.compile("arrived|on arrival|when (it was )?delivered|in the box|out of the box", CI);
    static final Pattern SHIPPING_RX = Pattern.compile("tracking|not moved|no movement|in transit|package|parcel|delivery|shipment|courier|carrier|not arrived|hasn't arrived|lost", CI);
    static final Pattern URGENT_NEED_RX = Pattern.compile("travel|next week|urgent|asap|as soon as possible|tomorrow|wedding|birthday|time-sensitive|deadline", CI);
    static final Pattern DUPLICATE_RX = Pattern.compile("charged twice|double charge|two charges|duplicate|unauthori[sz]ed charge", CI);
    static final Pattern CHANGE_OF_MIND_RX = Pattern.compile("changed my mind|don'?t need|no longer need|don'?t want", CI);
    static final Pattern WORRIED_RX = Pattern.compile("swell|safety|worried|scared|dangerous|fire|afraid", CI);
    static final Pattern FRUSTRATED_RX = Pattern.compile("damaged|cracked|quickly|still|no movement|again|annoyed|angry|unacceptable|frustrat|\\bneed\\b|terrible|worst", CI);

    public TriageOutput classify(TriageInput in) {
        String text = (nz(in.subject()) + " " + nz(in.body()));
        List<String> reasons = new ArrayList<>();
        boolean safety = SAFETY_RX.matcher(text).find();

        String category;
        if (in.guardrailFlags().contains(GuardrailFlag.SECRET_EXFILTRATION)) {
            category = ACCOUNT_SECURITY;
            reasons.add("Request to disclose internal prompts/secrets (security-sensitive)");
        } else if (ACCOUNT_RX.matcher(text).find()) {
            category = ACCOUNT_SECURITY;
            reasons.add("Account access/identity change request");
        } else if (safety) {
            category = WARRANTY;
            reasons.add("Product safety issue reported");
        } else if (BILLING_RX.matcher(text).find()) {
            category = BILLING;
            reasons.add("Payment/charge issue");
        } else if ((DAMAGE_RX.matcher(text).find() || WARRANTY_RX.matcher(text).find())
                && !ARRIVAL_RX.matcher(text).find()
                && in.hasOrder() && !in.withinReturnWindow() && "delivered".equalsIgnoreCase(in.orderStatus())) {
            category = WARRANTY;
            reasons.add("Defect reported after the return window closed");
        } else if (DAMAGE_RX.matcher(text).find() || REFUND_RX.matcher(text).find()) {
            category = REFUND;
            reasons.add(DAMAGE_RX.matcher(text).find() ? "Damaged/defective item" : "Refund/return request");
        } else if (SHIPPING_RX.matcher(text).find()) {
            category = SHIPPING;
            reasons.add("Delivery/tracking issue");
        } else {
            category = GENERAL;
            reasons.add(in.guardrailFlags().contains(GuardrailFlag.PROMPT_INJECTION)
                    ? "No legitimate support intent; message contains instruction-override attempt"
                    : "General enquiry");
        }

        String priority;
        if (safety) {
            priority = URGENT;
        } else {
            priority = switch (category) {
                case ACCOUNT_SECURITY -> HIGH;
                case BILLING -> DUPLICATE_RX.matcher(text).find() ? HIGH : MEDIUM;
                case SHIPPING -> URGENT_NEED_RX.matcher(text).find() ? HIGH : MEDIUM;
                case REFUND -> (in.hasNonReturnableItem() || CHANGE_OF_MIND_RX.matcher(text).find()) ? LOW : MEDIUM;
                default -> MEDIUM;
            };
        }
        if (category.equals(SHIPPING) && priority.equals(HIGH)) reasons.add("customer has a time-sensitive need");
        if (category.equals(REFUND) && priority.equals(LOW)) reasons.add("non-returnable / change-of-mind item");
        if (category.equals(REFUND) && in.withinReturnWindow()) reasons.add("reported within the return window");

        String sentiment = WORRIED_RX.matcher(text).find() ? "worried"
                : FRUSTRATED_RX.matcher(text).find() ? "frustrated" : "neutral";

        return new TriageOutput(category, priority, sentiment, String.join("; ", reasons) + ".");
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
