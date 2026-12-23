package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Gemini's documented OpenAI compatibility endpoint; no additional SDK is required. */
public final class GeminiClient implements LLMClient {
    public static final String DEFAULT_MODEL = "gemini-3.8-flash";
    private static final URI ENDPOINT = URI.create("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions");
    private final LLMClient delegate;
    public GeminiClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build(),
            System.getenv("GEMINI_API_KEY"), ENDPOINT, Duration.ofSeconds(60),
            System.getenv().getOrDefault("GEMINI_MODEL", DEFAULT_MODEL));
    }
    GeminiClient(HttpClient http, String key, URI endpoint, Duration timeout, String model) {
        delegate = new OpenAiCompatibleClient(http,key,endpoint,timeout,model,"Gemini",false);
    }
    @Override public CompletableFuture<JsonNode> completeStructured(String system, String prompt, String name, JsonNode schema) {
        return delegate.completeStructured(system,prompt,name,schema);
    }
}
