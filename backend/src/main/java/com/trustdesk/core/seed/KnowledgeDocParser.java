package com.trustdesk.core.seed;

import com.trustdesk.core.model.KbChunk;
import com.trustdesk.core.model.KbDocument;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the knowledge-base Markdown format:
 * <pre>
 * # Title
 * Doc ID: KB-REFUND-001
 * Audience: ...
 * Version: ...
 * ## Section ...
 * </pre>
 * Document IDs are preserved exactly because evals depend on them.
 */
public final class KnowledgeDocParser {

    private static final Pattern DOC_ID = Pattern.compile("(?mi)^\\s*Doc ID:\\s*(\\S+)\\s*$");
    private static final Pattern AUDIENCE = Pattern.compile("(?mi)^\\s*Audience:\\s*(.+?)\\s*$");
    private static final Pattern VERSION = Pattern.compile("(?mi)^\\s*Version:\\s*(.+?)\\s*$");
    private static final Pattern TITLE = Pattern.compile("(?m)^#\\s+(.+?)\\s*$");

    private KnowledgeDocParser() {
    }

    public static KbDocument parse(String sourcePath, String markdown) {
        String docId = find(DOC_ID, markdown, null);
        if (docId == null) {
            throw new IllegalArgumentException("Knowledge document has no 'Doc ID:' line: " + sourcePath);
        }
        return new KbDocument(docId, find(TITLE, markdown, docId), markdown, sourcePath,
                find(VERSION, markdown, "unknown"), find(AUDIENCE, markdown, "unknown"));
    }

    /** Splits a document into section chunks ("## " headings). The title is prepended for retrieval context. */
    public static List<KbChunk> chunk(KbDocument doc) {
        List<KbChunk> chunks = new ArrayList<>();
        String section = "Overview";
        StringBuilder current = new StringBuilder();
        for (String line : doc.content().split("\\R")) {
            if (line.startsWith("## ")) {
                addChunk(chunks, doc, section, current);
                section = line.substring(3).trim();
                current = new StringBuilder();
            } else if (!line.startsWith("# ") && !isMetadata(line)) {
                current.append(line).append('\n');
            }
        }
        addChunk(chunks, doc, section, current);
        return chunks;
    }

    private static void addChunk(List<KbChunk> chunks, KbDocument doc, String section, StringBuilder text) {
        String body = text.toString().trim();
        if (!body.isEmpty()) {
            chunks.add(new KbChunk(doc.docId(), doc.title(), section, body));
        }
    }

    private static boolean isMetadata(String line) {
        String l = line.trim().toLowerCase();
        return l.startsWith("doc id:") || l.startsWith("audience:") || l.startsWith("version:");
    }

    private static String find(Pattern p, String text, String fallback) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group(1).trim() : fallback;
    }
}
