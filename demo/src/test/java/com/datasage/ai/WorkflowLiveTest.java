package com.datasage.ai;

import com.datasage.analytics.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in provider integration using synthetic data only. */
@EnabledIfEnvironmentVariable(named="DATASAGE_GROQ_LIVE", matches="true")
class WorkflowLiveTest {
    @Test void realProviderCompletesReportsAndDatasetAwareFollowUp() throws Exception {
        List<String> datasets=List.of(
            "date,region,revenue,units\n2026-01-01,East,100,2\n2026-01-02,West,60,1\n2026-02-01,East,120,3\n2026-02-02,West,80,2\n2026-03-01,East,150,3\n2026-03-02,West,90,2\n",
            "product,rating,channel\nAlpha,2,Web\nAlpha,3,Store\nBeta,4,Web\nBeta,5,Store\nGamma,3,Web\nGamma,4,Store\n");
        int index=0;
        for (String csv : datasets) try (var engine=new DuckDBEngine(new CsvImporter().read(new StringReader(csv),"synthetic-workflow.csv"))) {
            var context=new DatasetContext(engine); context.seedOverview();
            var workflow=new AnalysisWorkflow(new GroqClient());
            var report=workflow.run(context,"Analyse the active dataset. Use the computed overview charts, request any missing statistics, and produce the full professional report.",true,System.out::println);
            assertEquals("FINAL_REPORT",report.phase()); assertEquals(12,report.report().size()); assertFalse(report.charts().isEmpty());
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(Path.of("target","workflow-live-"+index+".json").toFile(),report);
            if(index++==1) {
                var followUp=workflow.run(context,"Which products have the lowest customer satisfaction? Compare mean rating by product, sorted ascending, and show a bar chart.",false,System.out::println);
                assertFalse(followUp.charts().isEmpty());
                assertTrue(context.results().values().stream().anyMatch(r -> r.plan().metric().equals("rating") && r.plan().aggregation().equals("AVG")));
                new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(Path.of("target","workflow-live-follow-up.json").toFile(),followUp);
            }
        }
    }
}
