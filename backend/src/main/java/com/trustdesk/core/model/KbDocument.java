package com.trustdesk.core.model;

public record KbDocument(String docId, String title, String content, String sourcePath, String version, String audience) {
}
