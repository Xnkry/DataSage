package com.datasage.ai;

import com.datasage.analytics.*;
import com.datasage.model.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.junit.jupiter.api.Test;
import java.io.StringReader;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisWorkflowTest {
    private final ObjectMapper json = new ObjectMapper();
    private DuckDBEngine engine(String csv) throws Exception { return new DuckDBEngine(new CsvImporter().read(new StringReader(csv), "uploaded.csv")); }
    private AnalysisPlan plan(String group, String metric, String aggregate) {
        return new AnalysisPlan("chart", "Comparison", group.isEmpty()?"kpi":"bar", group, metric, aggregate, "NONE", List.of(), "DESC", 30);
    }
    private ObjectNode envelope(JsonNode context, String phase) {
        ObjectNode node = json.createObjectNode(); node.put("phase",phase).put("dataset_id",context.path("dataset_id").asText()).put("message", "Ready");
        for (String field : List.of("requested_operations","cleaning_plan","charts","report","warnings","suggested_questions")) node.putArray(field);
        return node;
    }
    private ObjectNode operation(JsonNode context, String id, String kind, AnalysisPlan plan) {
        var response = envelope(context,"ANALYSIS_PLAN");
        var op = response.withArray("requested_operations").addObject(); op.put("operation_id",id).put("kind",kind).set("plan",json.valueToTree(plan));
        return response;
    }
    private ObjectNode report(JsonNode context, boolean initial, String source) {
        var response = envelope(context, initial?"FINAL_REPORT":"FOLLOW_UP");
        String fact = context.path("facts").get(0).get(0).asText();
        if (source != null) for (var f : context.path("facts")) if (f.get(1).asText().startsWith("operation "+source) && f.get(1).asText().endsWith("value")) { fact=f.get(0).asText(); break; }
        for (String title : initial?AnalysisWorkflow.SECTIONS:List.of("Answer")) {
            var section = response.withArray("report").addObject();
            section.put("title",title).put("text", "The locally calculated evidence is {{"+fact+"}}. The available observations describe this sample; collection context and units remain unspecified.");
            section.putArray("evidence_ids").add(fact);
        }
        if (source!=null) {
            var chart = response.withArray("charts").addObject(); chart.put("chart_id","chart_"+source).put("operation_id",source)
                .put("title","Calculated comparison").put("purpose","Compare the selected measurement across groups.")
                .put("interpretation","The displayed calculated value is {{"+fact+"}}.")
                .put("limitations","This comparison describes the observed sample and does not establish causality.");
            chart.putArray("evidence_ids").add(fact);
        }
        return response;
    }
    @Test void multipleSchemasExecuteRealDuckDbThenReturnGroundedReports() throws Exception {
        String[] csvs = {"product,rating\nA,2\nB,4\nA,4\n", "region,revenue\nEast,10\nWest,30\nEast,20\n", "course,score\nMath,60\nArt,80\nMath,100\n"};
        String[] groups = {"product","region","course"}, metrics={"rating","revenue","score"};
        for (int i=0;i<csvs.length;i++) try (var engine=engine(csvs[i])) {
            DatasetContext context = new DatasetContext(engine); int index=i; AtomicInteger calls=new AtomicInteger();
            LLMClient fake=(system,prompt,name,schema)-> {
                try {
                    var input=json.readTree(prompt);
                    assertEquals(context.id(),input.path("dataset_id").asText());
                    assertEquals("uploaded.csv",input.path("filename").asText());
                    assertTrue(input.has("profile") && input.has("available_operations") && input.has("response_schema"));
                    assertTrue(system.contains("Never ask the user to manually perform calculations"));
                    if (calls.getAndIncrement()==0) return CompletableFuture.completedFuture(operation(input,"comparison","ANALYZE",plan(groups[index],metrics[index],"AVG")));
                    assertFalse(input.path("previous_results").isEmpty());
                    return CompletableFuture.completedFuture(report(input,true,"comparison"));
                } catch (Exception ex) { return CompletableFuture.failedFuture(ex); }
            };
            var result=new AnalysisWorkflow(fake).run(context,"Analyse the imported dataset",true,s->{});
            assertEquals("FINAL_REPORT",result.phase()); assertEquals(12,result.report().size()); assertEquals(2,calls.get());
            assertEquals(2,result.charts().getFirst().result().rows().size());
            assertFalse(result.report().getFirst().text().contains("{{"));
            assertEquals(List.of(4.0,30.0,80.0).get(i),result.charts().getFirst().result().rows().getFirst().get("value"));
        }
    }
    @Test void followUpsReceiveResultsAndHistoryButNewImportsDoNot() throws Exception {
        try (var first=engine("product,rating\nA,2\nB,4\n"); var second=engine("temperature\n10\n20\n")) {
            var context=new DatasetContext(first); context.addResult("rating_mean",first.analyze(plan("","rating","AVG")));
            context.remember("user","Which product is weakest?"); context.remember("assistant","A has the lower observed rating.");
            var prompt=json.readTree(new PromptBuilder().build(context,"Explain that result","").context());
            assertEquals(2,prompt.path("conversation").size()); assertEquals(1,prompt.path("previous_results").size());
            var next=new DatasetContext(second); var clean=new PromptBuilder().build(next,"Analyse","").context();
            assertNotEquals(context.id(),next.id()); assertFalse(clean.contains("rating_mean")); assertFalse(clean.contains("Which product"));
            LLMClient fake=(system,input,name,schema)-> { try { return CompletableFuture.completedFuture(report(json.readTree(input),false,"rating_mean")); } catch(Exception ex) { return CompletableFuture.failedFuture(ex); } };
            assertEquals("FOLLOW_UP",new AnalysisWorkflow(fake).run(context,"Explain that result",false,s->{}).phase());
        }
    }
    @Test void cleaningWaitsForApprovalAndPreservesOriginalFile() throws Exception {
        Path file=Files.createTempFile("datasage-original", ".csv");
        String csv="category,value\n A ,10\n A ,10\nB,\n"; Files.writeString(file,csv);
        try (var engine=new DuckDBEngine(new CsvImporter().read(file))) {
            var context=new DatasetContext(engine);
            assertEquals(1L,context.quality().get("duplicate_records"));
            assertEquals(2L,context.profile().getFirst().get("trimmed_records"));
            LLMClient fake=(system,input,name,schema)-> { try {
                var response=envelope(json.readTree(input),"CLEANING_PLAN");
                response.withArray("cleaning_plan").addObject().put("operation_id","deduplicate").put("action","DROP_DUPLICATES").put("reason","Repeated records");
                return CompletableFuture.completedFuture(response);
            } catch(Exception ex) { return CompletableFuture.failedFuture(ex); } };
            var outcome=new AnalysisWorkflow(fake).run(context,"Analyse",true,s->{});
            assertEquals(1,outcome.approvals().size()); assertEquals(3,engine.rowCount());
            context.resolveDuplicates("declined",false); assertEquals(3,engine.rowCount());
            context.resolveDuplicates("approved",true); assertEquals(2,engine.rowCount());
            assertEquals(3L,((Number)context.quality().get("original_rows")).longValue());
            assertEquals(1L,context.quality().get("original_duplicate_records"));
            assertEquals(csv,Files.readString(file)); assertEquals(" A ",engine.dataset().rows().getFirst().getFirst());
            assertEquals(1L,context.cleaningLog().getLast().get("affected_records"));
        } finally { Files.deleteIfExists(file); }
    }
    @Test void malformedAndUnsupportedRequestsAreBounded() throws Exception {
        try (var engine=engine("group,value\na,1\nb,2\n")) {
            var context=new DatasetContext(engine); AtomicInteger calls=new AtomicInteger();
            LLMClient fake=(system,input,name,schema)-> { try {
                return CompletableFuture.completedFuture(operation(json.readTree(input),"invalid_"+calls.incrementAndGet(),"ANALYZE",plan("missing_column","value","SUM")));
            } catch(Exception ex) { return CompletableFuture.failedFuture(ex); } };
            assertThrows(LLMException.class,()->new AnalysisWorkflow(fake).run(context,"Analyse",true,s->{}));
            assertEquals(AnalysisWorkflow.MAX_ITERATIONS,calls.get()); assertTrue(context.results().isEmpty());
        }
    }
    @Test void rejectsFabricatedNumericLiteralsThenAcceptsCorrectedEvidence() throws Exception {
        try (var engine=engine("value\n2\n4\n")) {
            var context=new DatasetContext(engine); AtomicInteger calls=new AtomicInteger();
            LLMClient fake=(system,input,name,schema)-> { try {
                var response=report(json.readTree(input),false,null);
                if(calls.getAndIncrement()==0) ((ObjectNode)response.path("report").get(0)).put("text","The mean is 9999.");
                else assertTrue(input.contains("Numerical claims must use fact tokens"));
                return CompletableFuture.completedFuture(response);
            } catch(Exception ex) { return CompletableFuture.failedFuture(ex); } };
            var outcome=new AnalysisWorkflow(fake).run(context,"Explain",false,s->{});
            assertEquals(2,calls.get()); assertFalse(outcome.report().getFirst().text().contains("9999"));
        }
    }
    @Test void timeoutAndMissingDatasetDoNotHangOrAskForSchema() throws Exception {
        LLMClient never=(system,input,name,schema)->new CompletableFuture<>();
        assertEquals("NO_ACTIVE_DATASET",new AnalysisWorkflow(never).run(null,"Analyse",true,s->{}).message());
        try (var engine=engine("value\n1\n")) {
            assertThrows(TimeoutException.class,()->new AnalysisWorkflow(never,Duration.ofMillis(100)).run(new DatasetContext(engine),"Analyse",true,s->{}));
        }
    }
    @Test void rateLimitRetryRespectsBudgetAndForeignDatasetIsRejected() throws Exception {
        try (var engine=engine("value\n1\n")) {
            var context=new DatasetContext(engine); AtomicInteger calls=new AtomicInteger();
            LLMClient fake=(system,input,name,schema)-> { try {
                if(calls.getAndIncrement()==0) return CompletableFuture.failedFuture(new LLMException(LLMException.Kind.RATE_LIMIT,"Rate limited",Duration.ofMillis(1)));
                return CompletableFuture.completedFuture(report(json.readTree(input),false,null));
            } catch(Exception ex) { return CompletableFuture.failedFuture(ex); } };
            assertEquals("FOLLOW_UP",new AnalysisWorkflow(fake).run(context,"Explain",false,s->{}).phase()); assertEquals(2,calls.get());
            LLMClient foreign=(system,input,name,schema)-> { try { var response=report(json.readTree(input),false,null); response.put("dataset_id","wrong"); return CompletableFuture.completedFuture(response); } catch(Exception ex) { return CompletableFuture.failedFuture(ex); } };
            assertThrows(LLMException.class,()->new AnalysisWorkflow(foreign).run(context,"Explain",false,s->{}));
        }
    }
    @Test void privateValuesStayLocalAndHistogramCountsAreComputed() throws Exception {
        try (var engine=engine("email,postal_code,value,date\nsecret@example.org,10000,1,2026-01-01\nother@example.org,20000,2,2026-02-01\nthird@example.org,30000,3,2026-03-01\n")) {
            var context=new DatasetContext(engine); context.seedOverview();
            var request=new PromptBuilder().build(context,"Analyse","");
            assertFalse(request.context().contains("secret@example.org"));
            assertFalse(DuckDBEngine.measurement(engine.dataset().columns().get(1)));
            assertThrows(IllegalArgumentException.class,()->engine.histogram("postal_code"));
            var histogram=engine.histogram("value"); assertEquals(3L,histogram.rows().stream().mapToLong(r->((Number)r.get("value")).longValue()).sum());
            assertEquals("2026-01-01",context.profile().getLast().get("first_date"));
            assertEquals(1.5,context.profile().get(2).get("q1"));
            assertEquals(0L,context.profile().get(2).get("potential_outliers"));
        }
    }
    @Test void productNamesRemainAvailableWhilePersonalNamesAreWithheld() throws Exception {
        try (var engine=engine("product_name,customer_name,rating\nKettle,Private Person,2\nToaster,Another Person,4\n")) {
            var request = new PromptBuilder().build(new DatasetContext(engine), "Compare product satisfaction", "");
            assertTrue(request.context().contains("product_name"));
            assertTrue(request.context().contains("Kettle"));
            assertFalse(request.context().contains("Private Person"));
            assertFalse(request.context().contains("customer_name"));
        }
    }
    @Test void currencyAndPunctuationInHeadersRemainUsable() throws Exception {
        try (var engine=engine("Product name,Revenue ($)\nKettle,10\nToaster,20\n")) {
            var context = new DatasetContext(engine);
            assertTrue(new PromptBuilder().build(context,"Compare revenue","").context().contains("Revenue ($)"));
            var result = engine.analyze(plan("Product name", "Revenue ($)", "SUM"));
            assertEquals(20.0, result.rows().getFirst().get("value"));
        }
    }
}
