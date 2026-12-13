package com.trustdesk.service;

import com.trustdesk.config.TrustDeskProperties;
import com.trustdesk.core.ai.AiProvider;
import com.trustdesk.core.ai.DeterministicAiProvider;
import com.trustdesk.core.guardrail.GuardrailEngine;
import com.trustdesk.core.model.KbChunk;
import com.trustdesk.core.model.KbDocument;
import com.trustdesk.core.pipeline.SupportAgentPipeline;
import com.trustdesk.core.retrieval.Bm25Index;
import com.trustdesk.core.seed.KnowledgeDocParser;
import com.trustdesk.core.tool.ToolActionValidator;
import com.trustdesk.domain.KnowledgeDocumentEntity;
import com.trustdesk.repo.KnowledgeDocumentRepository;
import com.trustdesk.repo.ToolDefinitionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Owns the (pure Java) SupportAgentPipeline built from persisted KB documents and the tool catalog. */
@Service
public class PipelineService {

    private static final Logger log = LoggerFactory.getLogger(PipelineService.class);

    private final KnowledgeDocumentRepository docs;
    private final ToolDefinitionRepository toolRepo;
    private final AiProvider aiProvider;
    private final DeterministicAiProvider deterministic;
    private final GuardrailEngine guardrails;
    private final TrustDeskProperties props;

    public PipelineService(KnowledgeDocumentRepository docs, ToolDefinitionRepository toolRepo, AiProvider aiProvider, DeterministicAiProvider deterministic, GuardrailEngine guardrails, TrustDeskProperties props) {
        this.docs = docs;
        this.toolRepo = toolRepo;
        this.aiProvider = aiProvider;
        this.deterministic = deterministic;
        this.guardrails = guardrails;
        this.props = props;
    }


    private volatile SupportAgentPipeline pipeline;

    public SupportAgentPipeline get() {
        SupportAgentPipeline p = pipeline;
        if (p == null) {
            synchronized (this) {
                if (pipeline == null) rebuild();
                p = pipeline;
            }
        }
        return p;
    }

    /** Rebuilds the retrieval index (and tool catalog) from the database; called after seeding/ingestion. */
    public synchronized void rebuild() {
        List<KbChunk> chunks = new ArrayList<>();
        Set<String> quarantined = new HashSet<>();
        for (KnowledgeDocumentEntity e : docs.findAll()) {
            KbDocument d = Mappers.toCore(e);
            chunks.addAll(KnowledgeDocParser.chunk(d));
            if (!e.isTrusted()) quarantined.add(e.getDocId());
        }
        Bm25Index index = new Bm25Index(chunks);
        ToolActionValidator tools = new ToolActionValidator(toolRepo.findAll().stream().map(Mappers::toCore).toList());
        this.pipeline = new SupportAgentPipeline(aiProvider, deterministic, guardrails, tools, index, quarantined,
                props.getRetrieval().getTopK());
        log.info("Pipeline ready: {} chunks indexed, quarantined docs={}, tools={}", index.size(), quarantined, tools.all().size());
    }
}
