package com.datasage.ai;

import com.datasage.analytics.*;
import com.fasterxml.jackson.databind.*;
import java.io.StringReader;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DatasetNarratorTest {
    private final ObjectMapper json = new ObjectMapper();
    @Test void usesCuratedFactsAndAttachesLocallyKnownValues() throws Exception {
        var data = new CsvImporter().read(new StringReader("region,revenue,email\nPrivatePlace,10,secret@example.com\nNorth,20,private@example.com\n"), "private-file.csv");
        try (var engine = new DuckDBEngine(data)) {
            LLMClient fake = (system, prompt, name, schema) -> {
                assertFalse(prompt.contains("PrivatePlace")); assertFalse(prompt.contains("secret@example.com")); assertFalse(prompt.contains("private-file"));
                assertFalse(prompt.contains("email ·"));
                try { return CompletableFuture.completedFuture(json.readTree("""
                    {"overview":"This table appears to describe revenue across regions.",
                    "findings":[{"factId":"f2","explanation":"Check missing cells before comparing categories."}],
                    "questions":["Compare average revenue by region."]}
                    """)); } catch (Exception ex) { throw new RuntimeException(ex); }
            };
            var narrative = new DatasetNarrator(fake).describe(data, engine.profile()).get();
            assertEquals("Missing cells", narrative.findings().getFirst().evidence().label());
            assertEquals(0L, narrative.findings().getFirst().evidence().value());
        }
    }
    @Test void rejectsFabricatedEvidenceAndNumericProse() throws Exception {
        var data = new CsvImporter().read(new StringReader("value\n10\n20\n"), "test.csv");
        try (var engine = new DuckDBEngine(data)) {
            for (String content : new String[]{
                    "{\"overview\":\"There are 999 rows.\",\"findings\":[{\"factId\":\"f0\",\"explanation\":\"An overview.\"}],\"questions\":[]}",
                    "{\"overview\":\"A numeric dataset.\",\"findings\":[{\"factId\":\"invented\",\"explanation\":\"A finding.\"}],\"questions\":[]}"}) {
                var response = json.readTree(content);
                LLMClient fake = (s,p,n,sc) -> CompletableFuture.completedFuture(response);
                assertThrows(ExecutionException.class, () -> new DatasetNarrator(fake).describe(data, engine.profile()).get());
            }
        }
    }
}
