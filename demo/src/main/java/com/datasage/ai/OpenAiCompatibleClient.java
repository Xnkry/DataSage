package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;
import static com.datasage.ai.LLMException.Kind.*;

/** Shared asynchronous transport for providers supporting OpenAI-compatible structured output. */
final class OpenAiCompatibleClient implements LLMClient {
    private final HttpClient http;
    private final String apiKey;
    private final URI endpoint;
    private final Duration timeout;
    private final String model, provider;
    private final boolean groq;

    OpenAiCompatibleClient(HttpClient http, String apiKey, URI endpoint, Duration timeout,
                           String model, String provider, boolean groq) {
        if (apiKey == null || apiKey.isBlank() || apiKey.contains("\n") || apiKey.contains("\r"))
            throw new LLMException(CONFIGURATION, "Configure the " + provider + " API key before using this provider.");
        if (model == null || !model.matches("[A-Za-z0-9_./-]{1,150}"))
            throw new LLMException(CONFIGURATION, "Configure a valid model identifier.");
        this.http=http; this.apiKey=apiKey.strip(); this.endpoint=endpoint; this.timeout=timeout;
        this.model=model; this.provider=provider; this.groq=groq;
    }
    @Override public CompletableFuture<JsonNode> completeStructured(String systemPrompt, String userPrompt,
                                                                    String schemaName, JsonNode schema) {
        final HttpRequest request;
        final JsonNode snapshot;
        try {
            if (systemPrompt == null || systemPrompt.isBlank() || userPrompt == null || userPrompt.isBlank()
                    || systemPrompt.length() + userPrompt.length() > 120000 || schemaName == null
                    || !schemaName.matches("[A-Za-z0-9_-]{1,64}"))
                throw new LLMException(INVALID_REQUEST, "Provide bounded prompts and a valid schema name.");
            StructuredJson.validateSchema(schema);
            snapshot = schema.deepCopy();
            if (snapshot.toString().length() > 32000) throw new LLMException(INVALID_REQUEST, "The JSON schema is too large.");
            ObjectNode body = StructuredJson.MAPPER.createObjectNode();
            body.put("model", model).put("stream", false).put("max_completion_tokens", schemaName.equals("datasage_workflow") ? 6144 : 2048);
            if (schemaName.equals("datasage_workflow")) {
                body.put("reasoning_effort", "low");
                if (groq) body.put("include_reasoning", false);
            }
            body.putArray("messages").addObject().put("role", "system").put("content", systemPrompt);
            ((com.fasterxml.jackson.databind.node.ArrayNode) body.get("messages"))
                    .addObject().put("role", "user").put("content", userPrompt);
            ObjectNode format = body.putObject("response_format");
            format.put("type", "json_schema");
            format.putObject("json_schema").put("name", schemaName).put("strict", true).set("schema", snapshot);
            request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json").header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        } catch (LLMException ex) { return CompletableFuture.failedFuture(ex); }
        catch (RuntimeException ex) {
            return CompletableFuture.failedFuture(new LLMException(INVALID_REQUEST, "Unable to build the model request."));
        }
        CompletableFuture<HttpResponse<String>> transport;
        try { transport = http.sendAsync(request, HttpResponse.BodyHandlers.ofString()); }
        catch (RuntimeException ex) { return CompletableFuture.failedFuture(new LLMException(NETWORK, "Unable to contact " + provider + ".")); }
        CompletableFuture<JsonNode> result = transport.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                .handle((response, failure) -> {
                    if (failure != null) {
                        Throwable root = failure;
                        while (root instanceof CompletionException && root.getCause() != null) root = root.getCause();
                        if (root instanceof HttpTimeoutException || root instanceof TimeoutException)
                            throw new LLMException(TIMEOUT, provider + " timed out. Please try again later.");
                        throw new LLMException(NETWORK, "Unable to contact " + provider + ". Check your internet connection.");
                    }
                    return decode(response, snapshot);
                });
        result.whenComplete((value, failure) -> { if (result.isCancelled()) transport.cancel(true); });
        return result;
    }
    private JsonNode decode(HttpResponse<String> response, JsonNode schema) {
        int status = response.statusCode();
        if (status == 401 || status == 403) throw new LLMException(AUTHENTICATION, provider + " rejected the API key or account permissions.");
        if (status == 429) throw new LLMException(RATE_LIMIT, provider + " rate limit reached. Wait before retrying.", retryAfter(response));
        if (status == 404 || status >= 500) throw new LLMException(UNAVAILABLE, provider + " or the requested model is unavailable.");
        if (status == 400 && groq) {
            try {
                JsonNode errorBody = StructuredJson.MAPPER.readTree(response.body());
                String code = errorBody == null ? "" : errorBody.path("error").path("code").asText();
                if (code.equals("json_validate_failed"))
                    throw new LLMException(INVALID_RESPONSE, provider + " could not generate a response matching the required JSON schema.");
                if (code.equals("context_length_exceeded"))
                    throw new LLMException(INVALID_REQUEST, "The dataset context exceeds the model's context window.");
            } catch (java.io.IOException ignored) { /* Never expose provider bodies or failed generations. */ }
        }
        if (status == 413) {
            String limits = "";
            // Only known numeric limit metadata is safe to expose, never the raw provider message.
            var matcher = java.util.regex.Pattern.compile("Limit (\\d+), Requested (\\d+)").matcher(response.body());
            if (matcher.find()) limits = " Token limit: " + matcher.group(1) + "; requested: " + matcher.group(2) + ".";
            throw new LLMException(INVALID_REQUEST, provider + " rejected the request size or token allowance (HTTP 413)." + limits);
        }
        if (status != 200) throw new LLMException(INVALID_REQUEST, provider + " rejected the request (HTTP " + status + "). Check model access and schema support.");
        try {
            if (response.body() == null || response.body().length() > 1048576)
                throw new LLMException(INVALID_RESPONSE, provider + " returned an oversized or empty response.");
            JsonNode envelope = StructuredJson.MAPPER.readTree(response.body());
            JsonNode choices = envelope == null ? null : envelope.get("choices");
            if (choices == null || !choices.isArray() || choices.size() != 1)
                throw new LLMException(INVALID_RESPONSE, provider + " returned an invalid completion response.");
            JsonNode choice = choices.get(0), message = choice.path("message");
            if (message.hasNonNull("refusal")) throw new LLMException(REFUSAL, "The model declined this request.");
            if (!choice.path("finish_reason").asText().equals("stop") || !message.path("content").isTextual()
                    || message.hasNonNull("tool_calls"))
                throw new LLMException(INVALID_RESPONSE, "The model response was incomplete or not a structured answer.");
            return StructuredJson.parseAndValidate(message.get("content").asText(), schema);
        } catch (java.io.IOException ex) {
            throw new LLMException(INVALID_RESPONSE, provider + " returned malformed JSON.");
        }
    }
    private Duration retryAfter(HttpResponse<?> response) {
        String value = response.headers().firstValue("Retry-After").orElse("");
        try {
            long seconds = Long.parseLong(value);
            return Duration.ofSeconds(Math.max(0, Math.min(seconds, 86400)));
        } catch (NumberFormatException ex) {
            try {
                long seconds = Duration.between(Instant.now(), ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).getSeconds();
                return Duration.ofSeconds(Math.max(0, Math.min(seconds, 86400)));
            } catch (RuntimeException ignored) { return Duration.ZERO; }
        }
    }
}
