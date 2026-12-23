package com.datasage.ai;

import com.datasage.analytics.*;
import com.datasage.model.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.StringReader;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatServiceTest {
    @Test void plannerGetsMetadataButNotRawRowsOrPrivateColumnNames() throws Exception {
        var data = new CsvImporter().read(new StringReader("region,revenue,email\nSecretRegion,12,private@example.com\n"), "data.csv");
        try (var engine = new DuckDBEngine(data)) {
            LLMClient fake = (system, prompt, name, schema) -> {
                assertFalse(prompt.contains("SecretRegion")); assertFalse(prompt.contains("private@example.com")); assertFalse(prompt.contains("\"name\":\"email\""));
                assertTrue(prompt.contains("revenue")); assertTrue(prompt.contains("[email removed]"));
                return CompletableFuture.completedFuture(new ObjectMapper().valueToTree(new AnalysisPlan("chart", "Revenue", "bar", "region", "revenue", "SUM", "NONE", List.of(), "DESC", 30)));
            };
            var plan = new ChatService(fake).plan(data, engine.profile(), "Compare revenue; contact me at private@example.com", List.of()).get();
            assertEquals(12.0, engine.analyze(plan).rows().getFirst().get("value"));
        }
    }
    @Test void fabricatedColumnAndExtraSqlAreRejected() throws Exception {
        var data = new CsvImporter().read(new StringReader("region,revenue\nNorth,12\n"), "data.csv");
        var json = new ObjectMapper();
        LLMClient fake = (s,p,n,schema) -> CompletableFuture.completedFuture(json.valueToTree(
                new AnalysisPlan("chart", "Bad", "bar", "unknown", "revenue", "SUM", "NONE", List.of(), "DESC", 30)));
        assertThrows(ExecutionException.class, () -> new ChatService(fake).plan(data, List.of(), "test", List.of()).get());
        LLMClient raw = (s,p,n,schema) -> CompletableFuture.completedFuture(json.createObjectNode().put("sql", "SELECT * FROM users"));
        assertThrows(ExecutionException.class, () -> new ChatService(raw).plan(data, List.of(), "test", List.of()).get());
    }
}
