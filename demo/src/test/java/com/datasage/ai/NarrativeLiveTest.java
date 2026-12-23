package com.datasage.ai;

import com.datasage.analytics.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="DATASAGE_GROQ_LIVE", matches="true")
class NarrativeLiveTest {
    @Test void realGroqExplainsSyntheticCsvWithVerifiedEvidence() throws Exception {
        var reader = new InputStreamReader(getClass().getResourceAsStream("/com/datasage/datasets/demo-sales.csv"), StandardCharsets.UTF_8);
        var data = new CsvImporter().read(reader, "Synthetic sales");
        try (var engine = new DuckDBEngine(data)) {
            var narrative = new DatasetNarrator(new GroqClient()).describe(data, engine.profile()).get(70, TimeUnit.SECONDS);
            assertFalse(narrative.overview().isBlank()); assertTrue(narrative.findings().size() >= 1);
            var facts = DatasetNarrator.facts(data, engine.profile());
            for (var finding : narrative.findings()) assertTrue(facts.contains(finding.evidence()));
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(Path.of("target", "dataset-narrative-live.json").toFile(), narrative);
        }
    }
}
