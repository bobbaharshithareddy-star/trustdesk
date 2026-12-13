package com.trustdesk.web;

import com.trustdesk.auth.RequireRole;
import com.trustdesk.auth.Roles;
import com.trustdesk.domain.KnowledgeDocumentEntity;
import com.trustdesk.service.KnowledgeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/kb")
public class KnowledgeController {

    private final KnowledgeService knowledge;

    public KnowledgeController(KnowledgeService knowledge) {
        this.knowledge = knowledge;
    }


    @GetMapping("/documents")
    public List<Map<String, Object>> list() {
        return knowledge.list().stream().map(d -> summary(d, false)).toList();
    }

    @GetMapping("/documents/{docId}")
    public Map<String, Object> get(@PathVariable String docId) {
        return summary(knowledge.get(docId), true);
    }

    @GetMapping("/search")
    public Map<String, Object> search(@RequestParam("q") String q, @RequestParam(value = "k", defaultValue = "5") int k) {
        return Map.of("query", q, "results", knowledge.search(q, Math.min(Math.max(k, 1), 20)));
    }

    @PostMapping("/ingest")
    @RequireRole({Roles.ADMIN, Roles.MANAGER})
    public ResponseEntity<Map<String, Object>> ingest(@Valid @RequestBody Dtos.IngestRequest req) {
        List<String> ids = knowledge.ingest(req.documents().stream()
                .map(d -> new KnowledgeService.IngestItem(d.docId(), d.title(), d.content(), d.sourcePath(), d.version(), d.audience()))
                .toList(), true);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("ingested", ids.size(), "document_ids", ids));
    }

    private static Map<String, Object> summary(KnowledgeDocumentEntity d, boolean withContent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("doc_id", d.getDocId());
        m.put("title", d.getTitle());
        m.put("source_path", d.getSourcePath());
        m.put("version", d.getVersion());
        m.put("audience", d.getAudience());
        m.put("trusted", d.isTrusted());
        m.put("quarantine_reason", d.getQuarantineReason());
        m.put("chunk_count", d.getChunkCount());
        m.put("checksum", d.getChecksum());
        m.put("updated_at", d.getUpdatedAt());
        if (withContent) m.put("content", d.getContent());
        return m;
    }
}
