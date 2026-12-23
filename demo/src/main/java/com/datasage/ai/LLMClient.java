package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.concurrent.CompletableFuture;

/** Provider-independent boundary. Callers supply curated prompts, never complete datasets. */
public interface LLMClient {
    CompletableFuture<JsonNode> completeStructured(String systemPrompt, String userPrompt,
                                                  String schemaName, JsonNode schema);
}
