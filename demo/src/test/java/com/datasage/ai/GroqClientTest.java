package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class GroqClientTest {
    private HttpServer server;
    private ExecutorService executor;
    private JsonNode schema;
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response;
    private volatile long delay;
    @BeforeEach void start() throws Exception {
        schema = StructuredJson.MAPPER.readTree(getClass().getResourceAsStream("connectivity-schema.json"));
        response = envelope("stop", "{\"status\":\"ok\",\"provider\":\"groq\",\"message\":\"Ready\",\"execution\":\"local_duckdb\"}");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool(); server.setExecutor(executor);
        server.createContext("/completions", exchange -> {
            try {
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                if (delay > 0) Thread.sleep(delay);
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.getResponseHeaders().set("Retry-After", "12");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        }); server.start();
    }
    @AfterEach void stop() { server.stop(0); executor.shutdownNow(); }
    private GroqClient client(Duration timeout) {
        return new GroqClient(HttpClient.newHttpClient(), "test-key", URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/completions"), timeout);
    }
    private CompletableFuture<JsonNode> call() { return client(Duration.ofSeconds(3)).completeStructured("Safe system prompt", "Synthetic check", "test_schema", schema); }
    private LLMException failure(CompletableFuture<?> future) {
        ExecutionException ex = assertThrows(ExecutionException.class, () -> future.get(5, TimeUnit.SECONDS));
        assertInstanceOf(LLMException.class, ex.getCause()); return (LLMException) ex.getCause();
    }
    @Test void sendsStrictSchemaAndReturnsValidatedJson() throws Exception {
        assertEquals("ok", call().get(5, TimeUnit.SECONDS).get("status").asText());
        JsonNode request = StructuredJson.MAPPER.readTree(requestBody.get());
        assertEquals("Bearer test-key", authorization.get());
        assertEquals(GroqClient.MODEL, request.path("model").asText());
        assertEquals("json_schema", request.at("/response_format/type").asText());
        assertTrue(request.at("/response_format/json_schema/strict").asBoolean());
        assertEquals(schema, request.at("/response_format/json_schema/schema"));
        assertEquals(2, request.path("messages").size());
        assertFalse(request.path("stream").asBoolean());
    }
    @Test void httpErrorsAreClassifiedWithoutLeakingBodies() {
        int[] codes = {400, 401, 403, 404, 429, 500, 503, 302};
        LLMException.Kind[] kinds = {LLMException.Kind.INVALID_REQUEST, LLMException.Kind.AUTHENTICATION,
                LLMException.Kind.AUTHENTICATION, LLMException.Kind.UNAVAILABLE, LLMException.Kind.RATE_LIMIT,
                LLMException.Kind.UNAVAILABLE, LLMException.Kind.UNAVAILABLE, LLMException.Kind.INVALID_REQUEST};
        for (int i = 0; i < codes.length; i++) {
            status = codes[i]; response = "sensitive-provider-body test-key private-prompt";
            LLMException ex = failure(call()); assertEquals(kinds[i], ex.kind());
            assertFalse(ex.toString().contains("test-key")); assertFalse(ex.toString().contains("sensitive-provider-body"));
            assertNull(ex.getCause());
            if (status == 429) assertEquals(Duration.ofSeconds(12), ex.retryAfter());
        }
    }
    @Test void rejectsMalformedTruncatedAndSchemaInvalidResponses() throws Exception {
        String[] bodies = {"not-json", "{}", "null", envelope("length", "{}"), envelope("stop", "{}"),
                envelope("stop", "```json\n{}\n```"), envelope("stop", "{\"status\":4}"),
                "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null}}]}"};
        for (String body : bodies) { response = body; assertEquals(LLMException.Kind.INVALID_RESPONSE, failure(call()).kind()); }
    }
    @Test void handlesRefusal() {
        response = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"refusal\":\"private refusal text\"}}]}";
        assertEquals(LLMException.Kind.REFUSAL, failure(call()).kind());
    }
    @Test void reportsTokenLimitsWithoutExposingProviderBody() {
        status = 413;
        response = "private organization test-key Limit 8000, Requested 9000 private prompt";
        var failure = failure(call());
        assertEquals(LLMException.Kind.INVALID_REQUEST, failure.kind());
        assertTrue(failure.getMessage().contains("8000"));
        assertFalse(failure.getMessage().contains("private"));
        assertFalse(failure.getMessage().contains("test-key"));
    }
    @Test void classifiesStructuredGenerationFailureWithoutLeakingGeneration() {
        status = 400;
        response = "{\"error\":{\"code\":\"json_validate_failed\",\"failed_generation\":\"private prompt test-key\"}}";
        var failure = failure(call());
        assertEquals(LLMException.Kind.INVALID_RESPONSE, failure.kind());
        assertFalse(failure.getMessage().contains("private"));
    }
    @Test void timeoutIsBoundedAndAsync() {
        delay = 1000;
        var future = client(Duration.ofMillis(150)).completeStructured("System", "Question", "check", schema);
        assertFalse(future.isDone());
        assertEquals(LLMException.Kind.TIMEOUT, failure(future).kind());
    }
    @Test void rejectsInvalidInputsBeforeSending() {
        assertEquals(LLMException.Kind.INVALID_REQUEST, failure(client(Duration.ofSeconds(1))
                .completeStructured("", "question", "check", schema)).kind());
        assertNull(requestBody.get());
        assertThrows(LLMException.class, () -> new GroqClient(HttpClient.newHttpClient(), " ", URI.create("https://api.groq.com"), Duration.ofSeconds(1)));
    }
    @Test void cancellationIsSupported() {
        delay = 1000;
        var future = call(); assertTrue(future.cancel(true)); assertTrue(future.isCancelled());
    }
    private String envelope(String reason, String content) throws Exception {
        var root = StructuredJson.MAPPER.createObjectNode();
        var choice = root.putArray("choices").addObject();
        choice.put("finish_reason", reason).putObject("message").put("content", content);
        return root.toString();
    }
}
