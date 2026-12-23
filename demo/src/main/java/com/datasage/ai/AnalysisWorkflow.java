package com.datasage.ai;

import com.datasage.analytics.*;
import com.datasage.model.*;
import com.fasterxml.jackson.databind.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.*;

/** Bounded orchestration. Runs only on an analytics worker, never the JavaFX application thread. */
public final class AnalysisWorkflow {
    public static final int MAX_ITERATIONS = 8, MAX_OPERATIONS = 24;
    public static final List<String> SECTIONS = List.of("Executive summary", "Dataset description", "Data quality assessment",
        "Cleaning methodology", "Descriptive statistical analysis", "Visualization analysis", "Relationships and correlations",
        "Important patterns and anomalies", "Key findings", "Limitations", "Recommendations", "Conclusion");
    public record Section(String title, String text, List<PromptBuilder.Fact> evidence) {}
    public record Chart(String id, String operationId, String title, String purpose, String interpretation,
                        String limitations, AnalysisResult result) {}
    public record Approval(String operationId, String action, String reason) {}
    public record Outcome(String phase, String message, List<Chart> charts, List<Section> report,
                          List<Approval> approvals, List<String> warnings, List<String> questions) {}
    private final LLMClient client;
    private final Duration budget;
    private final ObjectMapper json = new ObjectMapper();
    public AnalysisWorkflow(LLMClient client) { this(client, Duration.ofMinutes(5)); }
    public AnalysisWorkflow(LLMClient client, Duration budget) { this.client = client; this.budget = budget; }

    public Outcome run(DatasetContext context, String question, boolean initial, Consumer<String> progress) throws Exception {
        if (context == null) return new Outcome("ERROR", "NO_ACTIVE_DATASET", List.of(), List.of(), List.of(), List.of(), List.of());
        if (question == null || question.isBlank() || question.length()>1500) throw new IllegalArgumentException("Ask a question of up to 1,500 characters.");
        long deadline = System.nanoTime()+budget.toNanos();
        String feedback = initial ? "Initial analysis: produce the complete report after requesting any missing calculations." : "Follow-up: answer the user's question using the active dataset.";
        int executed = 0, retries = 0, formatRetries = 0;
        for (int turn=0;turn<MAX_ITERATIONS;turn++) {
            checkDeadline(deadline);
            progress.accept("Analysing the active dataset · step " + (turn+1) + " of " + MAX_ITERATIONS + "…");
            var request = new PromptBuilder().build(context, question, feedback);
            JsonNode response;
            CompletableFuture<JsonNode> future = client.completeStructured(request.system(), request.context(), "datasage_workflow", request.schema());
            try {
                response = future.get(Math.min(70_000, Math.max(1, TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime()))), TimeUnit.MILLISECONDS);
                response = StructuredJson.parseAndValidate(response.toString(), request.schema());
            } catch (ExecutionException ex) {
                if (ex.getCause() instanceof LLMException llm && llm.kind()==LLMException.Kind.INVALID_RESPONSE && formatRetries++<2) {
                    progress.accept("Retrying the structured response: " + llm.getMessage());
                    feedback = "The provider could not generate valid structured JSON. Return a smaller response matching the schema exactly; request calculations or provide the required evidence-grounded report.";
                    continue;
                }
                if (ex.getCause() instanceof LLMException llm && llm.kind()==LLMException.Kind.RATE_LIMIT && retries++<2) {
                    long delay = llm.retryAfter().isZero() ? 2000 : llm.retryAfter().toMillis();
                    if (delay > 120000 || TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime()) <= delay) throw llm;
                    progress.accept("The AI provider is rate limited. Retrying in " + Math.max(1, (delay+999)/1000) + " seconds…");
                    Thread.sleep(delay); continue;
                }
                if (ex.getCause() instanceof Exception cause) throw cause;
                throw ex;
            } finally { if (!future.isDone()) future.cancel(true); }
            if (!context.id().equals(response.path("dataset_id").asText())) throw invalid("The AI response belongs to a different dataset.");
            if (response.path("phase").asText().equals("ERROR"))
                throw invalid("The AI could not complete this analysis. Local results remain available.");
            if (response.path("requested_operations").size()>6 || response.path("cleaning_plan").size()>1)
                throw invalid("The AI requested too many operations in a single step.");
            if (!response.path("cleaning_plan").isEmpty()) {
                var clean = response.path("cleaning_plan").get(0);
                String id = clean.path("operation_id").asText();
                if (!id.matches("[A-Za-z][A-Za-z0-9_-]{0,63}")) throw invalid("Invalid cleaning operation ID.");
                // Approval text is local so a model cannot disguise what the button will do.
                String reason = "Remove " + context.quality().get("duplicate_records") + " repeated records from the working table? "
                    + "Identical records may represent legitimate repeated observations. The original CSV and imported table will be retained.";
                return new Outcome("CLEANING_PLAN", "Review the proposed cleaning operation.", List.of(), List.of(),
                    List.of(new Approval(id, "DROP_DUPLICATES", reason)), List.of(), List.of());
            }
            if (!response.path("requested_operations").isEmpty()) {
                if (executed+response.path("requested_operations").size()>MAX_OPERATIONS) throw invalid("The analysis operation limit was reached.");
                List<String> errors = new ArrayList<>();
                for (var operation : response.path("requested_operations")) {
                    checkDeadline(deadline); executed++;
                    try {
                        String id = operation.path("operation_id").asText(); context.claimOperation(id);
                        String kind = operation.path("kind").asText();
                        if (kind.equals("PROFILE")) { context.refresh(); continue; }
                        var plan = json.treeToValue(operation.get("plan"), AnalysisPlan.class);
                        validateAccess(context, plan);
                        progress.accept("Calculating " + (kind.equals("HISTOGRAM") ? "a distribution" : "requested statistics") + " locally…");
                        var result = kind.equals("HISTOGRAM") ? context.engine().histogram(plan.metric()) : context.engine().analyze(plan);
                        context.addResult(id, result);
                    } catch (IllegalArgumentException ex) { errors.add("Operation rejected: " + ex.getMessage()); }
                }
                feedback = errors.isEmpty() ? "Requested operations completed. Interpret the actual previous_results and facts, or request further calculations."
                    : String.join(" ", errors) + " Correct unsupported operations using new IDs; no result exists for rejected operations.";
                continue;
            }
            String phase = response.path("phase").asText();
            if (!Set.of("FINAL_REPORT", "FOLLOW_UP").contains(phase) || initial && !phase.equals("FINAL_REPORT")) {
                feedback = "No operations were requested. Return FINAL_REPORT (initial analysis) or FOLLOW_UP (question) with evidence, or request supported operations."; continue;
            }
            try {
                var outcome = finish(context, response, request, initial);
                context.remember("user", question);
                String answer = outcome.report().stream().map(s -> s.title()+": "+s.text()).collect(java.util.stream.Collectors.joining("\n"));
                context.remember("assistant", answer.substring(0, Math.min(4000, answer.length())));
                return outcome;
            } catch (IllegalArgumentException ex) {
                progress.accept("Checking report evidence: requesting a correction. " + ex.getMessage());
                feedback = "The final response was rejected: " + ex.getMessage() + " Use supplied evidence IDs and {{fact_id}} tokens for all numbers. Complete the requested report.";
            }
        }
        throw invalid("The bounded analysis loop ended before a verified report was available. Local results remain available; try a narrower follow-up.");
    }
    private void validateAccess(DatasetContext context, AnalysisPlan plan) {
        new QueryValidator().validate(context.engine().dataset(), plan);
        for (String name : List.of(plan.groupBy(), plan.metric())) {
            if (name.isBlank() || name.equals("*")) continue;
            var col = new QueryValidator().column(context.engine().dataset(), name);
            if (!PromptBuilder.visible(col)) throw new IllegalArgumentException("A requested column is private or unavailable.");
            if (col.type()==ColumnMetadata.Type.NUMBER && !DuckDBEngine.measurement(col) && !plan.aggregation().equals("COUNT"))
                throw new IllegalArgumentException("Identifiers and codes cannot be used as numeric measurements.");
        }
        for (var f : plan.filters()) if (!PromptBuilder.visible(new QueryValidator().column(context.engine().dataset(), f.column())))
            throw new IllegalArgumentException("A filter references a private column.");
    }
    private Outcome finish(DatasetContext context, JsonNode response, PromptBuilder.Request request, boolean initial) {
        List<Section> sections = new ArrayList<>();
        for (var section : response.path("report")) {
            var evidence = evidence(section, request);
            sections.add(new Section(prose(section.path("title").asText(), request, context),
                prose(section.path("text").asText(), request, context), evidence));
        }
        if (sections.isEmpty() || sections.size()>16) throw new IllegalArgumentException("A report with evidence is required.");
        if (initial && !sections.stream().map(Section::title).toList().containsAll(SECTIONS))
            throw new IllegalArgumentException("The initial report must contain all required section titles.");
        List<Chart> charts = new ArrayList<>(); Set<String> ids = new HashSet<>(), sources = new HashSet<>();
        for (var chart : response.path("charts")) {
            if (charts.size()>=12 || !ids.add(chart.path("chart_id").asText())) throw new IllegalArgumentException("Chart identifiers must be unique, with at most twelve charts.");
            String source = chart.path("operation_id").asText();
            var result = context.results().get(source);
            if (result == null || !PromptBuilder.safeResult(context, result) || !sources.add(source)) throw new IllegalArgumentException("Charts must reference unique, available executed operations.");
            evidence(chart, request);
            charts.add(new Chart(chart.path("chart_id").asText(), source,
                prose(chart.path("title").asText(), request, context), prose(chart.path("purpose").asText(), request, context),
                prose(chart.path("interpretation").asText(), request, context), prose(chart.path("limitations").asText(), request, context), result));
        }
        if (initial && charts.isEmpty() && context.results().values().stream().anyMatch(r -> PromptBuilder.safeResult(context,r)))
            throw new IllegalArgumentException("Interpret and reference the relevant executed charts.");
        List<String> warnings = new ArrayList<>();
        for (var warning : response.path("warnings")) warnings.add(prose(warning.asText(), request, context));
        List<String> questions = new ArrayList<>();
        for (var q : response.path("suggested_questions")) if (q.asText().length()<=1500 && questions.size()<4) questions.add(q.asText());
        return new Outcome(response.path("phase").asText(), "Analysis complete using locally computed evidence.", charts, sections, List.of(), warnings, questions);
    }
    private List<PromptBuilder.Fact> evidence(JsonNode entry, PromptBuilder.Request request) {
        List<PromptBuilder.Fact> facts = new ArrayList<>();
        for (var id : entry.path("evidence_ids")) {
            var fact = request.facts().get(id.asText()); if (fact==null) throw new IllegalArgumentException("Unknown evidence ID."); facts.add(fact);
        }
        if (facts.isEmpty()) throw new IllegalArgumentException("Each report section and chart needs supporting evidence IDs.");
        Set<String> cited = new HashSet<>(); facts.forEach(f -> cited.add(f.id()));
        for (String field : List.of("text", "interpretation", "purpose", "limitations", "title")) {
            Matcher tokens = Pattern.compile("\\{\\{(f[0-9]+)}}").matcher(entry.path(field).asText());
            while (tokens.find()) if (!cited.contains(tokens.group(1)))
                throw new IllegalArgumentException("Every fact token must also be cited in evidence_ids.");
        }
        return List.copyOf(facts);
    }
    private String prose(String text, PromptBuilder.Request request, DatasetContext context) {
        if (text.isBlank() || text.length()>16000) throw new IllegalArgumentException("Missing or excessive report text.");
        Matcher matcher = Pattern.compile("\\{\\{(f[0-9]+)}}").matcher(text);
        StringBuffer rendered = new StringBuffer();
        while (matcher.find()) {
            var fact = request.facts().get(matcher.group(1));
            if (fact==null) throw new IllegalArgumentException("Unknown numerical evidence token.");
            matcher.appendReplacement(rendered, Matcher.quoteReplacement(Objects.toString(fact.value())));
        }
        matcher.appendTail(rendered);
        String literals = text.replaceAll("\\{\\{f[0-9]+}}", "evidence");
        for (var column : context.engine().dataset().columns()) literals = literals.replace(column.name(), "column");
        if (literals.matches("(?s).*\\d.*") || literals.contains("{{") || literals.contains("}}"))
            throw new IllegalArgumentException("Numerical claims must use fact tokens, not literal numbers.");
        if (Pattern.compile("(?i)\\b(zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|thousand|million|billion)\\b").matcher(literals).find())
            throw new IllegalArgumentException("Use fact tokens instead of spelling out numbers.");
        return rendered.toString();
    }
    private void checkDeadline(long deadline) throws InterruptedException, TimeoutException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Analysis cancelled.");
        if (System.nanoTime()>=deadline) throw new TimeoutException("Analysis time budget exceeded.");
    }
    private static LLMException invalid(String message) { return new LLMException(LLMException.Kind.INVALID_RESPONSE, message); }
}
