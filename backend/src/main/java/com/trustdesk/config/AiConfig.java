package com.trustdesk.config;

import com.trustdesk.core.ai.AiProvider;
import com.trustdesk.core.ai.DeterministicAiProvider;
import com.trustdesk.core.ai.OpenAiCompatibleProvider;
import com.trustdesk.core.guardrail.GuardrailEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/** Selects the AI provider via TRUSTDESK_AI_PROVIDER. The deterministic provider is always available as fallback. */
@Configuration
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    public DeterministicAiProvider deterministicAiProvider() {
        return new DeterministicAiProvider();
    }

    @Bean
    @Primary
    public AiProvider aiProvider(TrustDeskProperties props, DeterministicAiProvider deterministic) {
        TrustDeskProperties.OpenAi o = props.getAi().getOpenai();
        if ("openai".equalsIgnoreCase(props.getAi().getProvider())) {
            if (o.getApiKey() == null || o.getApiKey().isBlank()) {
                log.warn("TRUSTDESK_AI_PROVIDER=openai but OPENAI_API_KEY is empty; using deterministic provider");
                return deterministic;
            }
            log.info("Using OpenAI-compatible provider: {} model={}", o.getBaseUrl(), o.getModel());
            return new OpenAiCompatibleProvider(o.getBaseUrl(), o.getApiKey(), o.getModel(), o.getTimeoutSeconds());
        }
        log.info("Using deterministic AI provider (offline, reproducible)");
        return deterministic;
    }

    @Bean
    public GuardrailEngine guardrailEngine() {
        return new GuardrailEngine();
    }
}
