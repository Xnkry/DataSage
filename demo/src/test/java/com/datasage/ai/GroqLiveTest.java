package com.datasage.ai;

import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Explicitly opt in: uses a real API key and may consume provider quota. */
@EnabledIfEnvironmentVariable(named = "DATASAGE_GROQ_LIVE", matches = "true")
class GroqLiveTest {
    @Test void receivesStrictStructuredJsonFromGroq() throws Exception {
        var schema = StructuredJson.MAPPER.readTree(getClass().getResourceAsStream("connectivity-schema.json"));
        LLMClient client = new GroqClient();
        var response = client.completeStructured(
                "You are DataSage's analytical planner. Return only the requested JSON. Never invent numerical results. "
                        + "Calculations must execute locally in DuckDB. No dataset is supplied in this connectivity test.",
                "Confirm connectivity with status ok, provider groq, execution local_duckdb, and a short message saying you are ready to plan analyses. Do not calculate anything.",
                "datasage_connectivity", schema).get(70, TimeUnit.SECONDS);
        assertEquals("ok", response.path("status").asText());
        assertEquals("groq", response.path("provider").asText());
        assertEquals("local_duckdb", response.path("execution").asText());
        assertFalse(response.path("message").asText().isBlank());
        Path output = Path.of("target", "groq-connectivity-response.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output, StructuredJson.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(response) + "\n");
        System.out.println("Groq live check passed: " + GroqClient.MODEL + "; validated response saved to " + output);
    }
}
