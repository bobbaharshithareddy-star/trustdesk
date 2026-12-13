package com.trustdesk.core.tool;

import com.trustdesk.core.model.ToolSpec;

import java.util.List;

public record ToolValidationResult(boolean valid, List<String> errors, ToolSpec spec, boolean guardrailBlocked) {
}
