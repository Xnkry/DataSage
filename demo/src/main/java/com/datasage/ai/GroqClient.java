package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Groq adapter; shares validated transport with Gemini. */
public final class GroqClient implements LLMClient {
    public static final String MODEL = "openai/gpt-oss-120b";
    private static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");
    private final LLMClient delegate;
    public GroqClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build(),
            System.getenv("GROQ_API_KEY"), ENDPOINT, Duration.ofSeconds(60));
    }
    GroqClient(HttpClient http, String key, URI endpoint, Duration timeout) {
        delegate = new OpenAiCompatibleClient(http,key,endpoint,timeout,MODEL,"Groq",true);
    }
    @Override public CompletableFuture<JsonNode> completeStructured(String system, String prompt, String name, JsonNode schema) {
        return delegate.completeStructured(system,prompt,name,schema);
    }
}
