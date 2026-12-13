package com.trustdesk.core.ai;

/**
 * Default provider: offline, reproducible, no API key required. Used for the demo, the eval runner and tests.
 */
public class DeterministicAiProvider implements AiProvider {

    private final HeuristicTriageClassifier classifier = new HeuristicTriageClassifier();

    @Override
    public String name() {
        return "deterministic";
    }

    @Override
    public String model() {
        return "trustdesk-heuristic-v1";
    }

    @Override
    public TriageOutput classify(TriageInput input) {
        return classifier.classify(input);
    }

    @Override
    public String writeDraft(DraftWritingRequest request) {
        return request.deterministicDraft();
    }
}
