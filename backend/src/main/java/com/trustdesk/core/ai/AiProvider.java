package com.trustdesk.core.ai;

/**
 * Adapter boundary for the AI model. Everything model-specific lives behind this interface so it can be
 * swapped (deterministic / OpenAI-compatible / others) and mocked in tests.
 *
 * Safety-critical decisions (escalation, tool actions, citations) are NOT delegated to the provider; they
 * are made by the PolicyEngine and enforced by the GuardrailEngine.
 */
public interface AiProvider {

    String name();

    String model();

    TriageOutput classify(TriageInput input);

    /** Turns approved policy segments into a customer-facing reply that keeps the [KB-...] citation tags. */
    String writeDraft(DraftWritingRequest request);

    class AiProviderException extends RuntimeException {
        public AiProviderException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
