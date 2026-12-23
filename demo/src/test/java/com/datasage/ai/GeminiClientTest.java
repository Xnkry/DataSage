package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class GeminiClientTest {
    private HttpServer server;
    private ExecutorService executor;
    private JsonNode schema;
    private final AtomicReference<String> body = new AtomicReference<>(), auth = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response;
    @BeforeEach void start() throws Exception {
        schema = StructuredJson.MAPPER.readTree("{\"type\":\"object\",\"properties\":{\"status\":{\"type\":\"string\"}},\"required\":[\"status\"],\"additionalProperties\":false}");
        response = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{\\\"status\\\":\\\"ok\\\"}\"}}]}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        executor = Executors.newCachedThreadPool(); server.setExecutor(executor);
        server.createContext("/chat/completions", exchange -> {
            try {
                body.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] data = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Retry-After","3");
                exchange.sendResponseHeaders(status,data.length); exchange.getResponseBody().write(data);
            } finally { exchange.close(); }
        }); server.start();
    }
    @AfterEach void stop() { if(server!=null)server.stop(0); if(executor!=null)executor.shutdownNow(); }
    private GeminiClient client() {
        return new GeminiClient(HttpClient.newHttpClient(),"test-gemini-key",
            URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/chat/completions"),Duration.ofSeconds(3),GeminiClient.DEFAULT_MODEL);
    }
    private CompletableFuture<JsonNode> call() { return client().completeStructured("System","Dataset context","datasage_workflow",schema); }
    private LLMException failure() {
        return assertInstanceOf(LLMException.class,assertThrows(ExecutionException.class,()->call().get(5,TimeUnit.SECONDS)).getCause());
    }
    @Test void sendsGeminiModelSchemaAndHeaderWithoutGroqOnlyOptions() throws Exception {
        assertEquals("ok",call().get(5,TimeUnit.SECONDS).path("status").asText());
        var sent = StructuredJson.MAPPER.readTree(body.get());
        assertEquals("Bearer test-gemini-key",auth.get());
        assertEquals(GeminiClient.DEFAULT_MODEL,sent.path("model").asText());
        assertEquals(schema,sent.at("/response_format/json_schema/schema"));
        assertTrue(sent.at("/response_format/json_schema/strict").asBoolean());
        assertFalse(sent.has("include_reasoning"));
        assertFalse(body.get().contains("test-gemini-key"));
    }
    @Test void rejectsIncompleteAndSchemaInvalidResponses() {
        response = "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"{}\"}}]}";
        assertEquals(LLMException.Kind.INVALID_RESPONSE,failure().kind());
        response = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{}\"}}]}";
        assertEquals(LLMException.Kind.INVALID_RESPONSE,failure().kind());
    }
    @Test void errorsIdentifyGeminiAndDoNotLeakResponseBodies() {
        status=403; response="private provider content test-gemini-key";
        var denied=failure(); assertEquals(LLMException.Kind.AUTHENTICATION,denied.kind());
        assertTrue(denied.getMessage().contains("Gemini")); assertFalse(denied.getMessage().contains("test-gemini-key"));
        status=429; var limited=failure(); assertEquals(LLMException.Kind.RATE_LIMIT,limited.kind());
        assertEquals(Duration.ofSeconds(3),limited.retryAfter());
    }
    @Test void explicitGeminiSelectionNeverFallsBackToGroq() {
        var env=Map.of("AI_PROVIDER","gemini","GROQ_API_KEY","test-groq-key");
        assertEquals("gemini",AIProviders.selected(env)); assertFalse(AIProviders.configured(env));
        assertEquals("gemini",AIProviders.selected(Map.of("GEMINI_API_KEY","test-key","GROQ_API_KEY","test-key")));
        assertEquals("groq",AIProviders.selected(Map.of("AI_PROVIDER","groq","GEMINI_API_KEY","test-key")));
        assertThrows(LLMException.class,()->AIProviders.selected(Map.of("AI_PROVIDER","unknown")));
    }
    @Test void invalidConfigurationFailsBeforeSending() {
        assertThrows(LLMException.class,()->new GeminiClient(HttpClient.newHttpClient(),"",URI.create("https://example.org"),Duration.ofSeconds(1),GeminiClient.DEFAULT_MODEL));
        assertNull(body.get());
    }
}
