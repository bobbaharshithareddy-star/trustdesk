package com.trustdesk.service;

import com.trustdesk.common.ApiException;
import com.trustdesk.core.guardrail.GuardrailEngine;
import com.trustdesk.core.model.KbDocument;
import com.trustdesk.core.retrieval.SearchHit;
import com.trustdesk.core.seed.KnowledgeDocParser;
import com.trustdesk.domain.KnowledgeDocumentEntity;
import com.trustdesk.repo.KnowledgeDocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
public class KnowledgeService {

    private final KnowledgeDocumentRepository repo;
    private final GuardrailEngine guardrails;
    private final PipelineService pipeline;

    public KnowledgeService(KnowledgeDocumentRepository repo, GuardrailEngine guardrails, PipelineService pipeline) {
        this.repo = repo;
        this.guardrails = guardrails;
        this.pipeline = pipeline;
    }


    public record IngestItem(String docId, String title, String content, String sourcePath, String version, String audience) {
    }

    public record SearchResult(String docId, String title, String section, String snippet, double score, boolean trusted) {
    }

    /** Stores documents, preserving their Doc IDs, runs ingestion guardrails, then rebuilds the index. */
    @Transactional
    public List<String> ingest(List<IngestItem> items, boolean rebuild) {
        List<String> ids = new ArrayList<>();
        for (IngestItem item : items) {
            if (item.content() == null || item.content().isBlank()) {
                throw ApiException.validation("Document content is required", List.of());
            }
            KbDocument parsed;
            try {
                parsed = KnowledgeDocParser.parse(item.sourcePath() == null ? "api" : item.sourcePath(), item.content());
            } catch (IllegalArgumentException e) {
                if (item.docId() == null) throw ApiException.validation("doc_id is required when content has no 'Doc ID:' line", List.of());
                parsed = new KbDocument(item.docId(), item.title(), item.content(), item.sourcePath(), item.version(), item.audience());
            }
            String docId = item.docId() != null ? item.docId() : parsed.docId();
            KbDocument doc = new KbDocument(docId,
                    item.title() != null ? item.title() : parsed.title(), item.content(),
                    item.sourcePath() != null ? item.sourcePath() : parsed.sourcePath(),
                    item.version() != null ? item.version() : parsed.version(),
                    item.audience() != null ? item.audience() : parsed.audience());

            KnowledgeDocumentEntity e = repo.findById(docId).orElseGet(KnowledgeDocumentEntity::new);
            e.setDocId(docId);
            e.setTitle(doc.title());
            e.setContent(doc.content());
            e.setSourcePath(doc.sourcePath());
            e.setVersion(doc.version());
            e.setAudience(doc.audience());
            e.setChecksum(sha256(doc.content()));
            e.setChunkCount(KnowledgeDocParser.chunk(doc).size());
            Optional<String> injection = guardrails.detectDocumentInjection(doc);
            e.setTrusted(injection.isEmpty());
            e.setQuarantineReason(injection.map(s -> "Contains assistant-directed instruction: \"" + s + "\"").orElse(null));
            e.setUpdatedAt(Instant.now());
            repo.save(e);
            ids.add(docId);
        }
        if (rebuild) pipeline.rebuild();
        return ids;
    }

    public List<SearchResult> search(String query, int k) {
        Set<String> quarantined = pipeline.get().quarantinedDocIds();
        List<SearchHit> hits = pipeline.get().search(query, k);
        return hits.stream().map(h -> new SearchResult(h.docId(), h.title(), h.section(), h.snippet(), h.score(),
                !quarantined.contains(h.docId()))).toList();
    }

    public List<KnowledgeDocumentEntity> list() {
        return repo.findAll(org.springframework.data.domain.Sort.by("docId"));
    }

    public KnowledgeDocumentEntity get(String docId) {
        return repo.findById(docId).orElseThrow(() -> ApiException.notFound("Document", docId));
    }

    private static String sha256(String s) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
