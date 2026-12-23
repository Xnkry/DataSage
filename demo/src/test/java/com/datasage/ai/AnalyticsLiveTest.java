package com.datasage.ai;

import com.datasage.analytics.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="DATASAGE_GROQ_LIVE", matches="true")
class AnalyticsLiveTest {
    @Test void realGroqPlanExecutesAgainstLocalSyntheticCsv() throws Exception {
        var reader = new InputStreamReader(getClass().getResourceAsStream("/com/datasage/datasets/demo-sales.csv"), StandardCharsets.UTF_8);
        var dataset = new CsvImporter().read(reader, "synthetic-sales");
        try (var engine = new DuckDBEngine(dataset)) {
            var plan = new ChatService(new GroqClient()).plan(dataset, engine.profile(),
                    "Show a bar chart of total revenue by region, no filters, sort descending, limit 30.", List.of()).get(70, TimeUnit.SECONDS);
            assertEquals("SUM", plan.aggregation()); assertEquals("region", plan.groupBy()); assertEquals("revenue", plan.metric());
            var result = engine.analyze(plan);
            assertEquals(3, result.rows().size());
            Map<String,Double> expected = Map.of("North",11300.0,"South",10560.0,"West",6260.0);
            for (var row : result.rows()) assertEquals(expected.get(row.get("dimension")), ((Number)row.get("value")).doubleValue());
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(Path.of("target", "analytics-live-result.json").toFile(), result);
        }
    }
}
