package com.datasage.ai;

import java.util.*;

/** Explicit selection never silently falls back to another provider or its billing account. */
public final class AIProviders {
    private AIProviders() {}
    static String selected(Map<String,String> env) {
        String selected = env.getOrDefault("AI_PROVIDER", "").strip().toLowerCase(Locale.ROOT);
        if (selected.isEmpty() || selected.equals("auto"))
            return env.getOrDefault("GEMINI_API_KEY", "").isBlank() ? "groq" : "gemini";
        if (!Set.of("gemini", "groq").contains(selected))
            throw new LLMException(LLMException.Kind.CONFIGURATION, "AI_PROVIDER must be gemini, groq or auto.");
        return selected;
    }
    public static boolean configured() {
        try { return configured(System.getenv()); }
        catch (LLMException ex) { return false; }
    }
    static boolean configured(Map<String,String> env) {
        return !env.getOrDefault(selected(env).equals("gemini") ? "GEMINI_API_KEY" : "GROQ_API_KEY", "").isBlank();
    }
    public static LLMClient create() {
        return selected(System.getenv()).equals("gemini") ? new GeminiClient() : new GroqClient();
    }
}
