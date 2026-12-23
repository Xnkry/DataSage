package com.datasage.controller;

import com.datasage.Main;
import com.datasage.auth.Account;
import com.datasage.ai.*;
import com.datasage.analytics.*;
import com.datasage.model.*;
import com.datasage.visualization.ChartRenderer;
import com.datasage.ui.InsightField;
import javafx.scene.Node;
import javafx.animation.ScaleTransition;
import javafx.util.Duration;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.web.WebView;
import javafx.stage.FileChooser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class WorkspaceController implements ViewController {
    @FXML private Label sidebarName, sidebarEmail, datasetInfo, status;
    @FXML private Button importButton, demoButton, exportButton, sendButton, suggestion;
    @FXML private ComboBox<Loaded> datasetPicker;
    @FXML private TableView<Map<String,Object>> preview, statistics;
    @FXML private TabPane tabs;
    @FXML private Tab previewTab, statisticsTab, chartsTab;
    @FXML private TilePane chartCards;
    @FXML private VBox messages, studioContent, narrativeBox, resultsSection;
    @FXML private HBox datasetStrip, metricStrip;
    @FXML private StackPane heroPane;
    @FXML private InsightField insightField;
    @FXML private CheckBox reducedMotion;
    @FXML private ScrollPane chatScroll;
    @FXML private TextArea question;
    @FXML private ProgressIndicator busy;
    private Main app;
    private volatile boolean disposed;
    private Loaded current;
    private Task<?> active;
    private final List<DuckDBEngine> openedEngines = new ArrayList<>();
    private final List<WebView> charts = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "datasage-analytics"); t.setDaemon(true); return t; });
    private final ObjectMapper json = new ObjectMapper();
    private final java.util.function.Supplier<LLMClient> clientFactory;
    private final boolean automaticAnalysis;
    public WorkspaceController() {
        clientFactory = AIProviders::create;
        automaticAnalysis = AIProviders.configured();
    }
    /** Transport injection allows the full JavaFX workflow to be exercised without external services. */
    public WorkspaceController(LLMClient client) { clientFactory = () -> client; automaticAnalysis = true; }
    private static final class Loaded {
        final DuckDBEngine engine; final DatasetContext context; List<Map<String,Object>> profile;
        AnalysisWorkflow.Outcome analysis;
        final Map<AnalysisResult, AnalysisWorkflow.Chart> interpretations = new HashMap<>();
        final List<AnalysisResult> results = new ArrayList<>(); final List<String> questions = new ArrayList<>();
        final List<String[]> conversation = new ArrayList<>();
        DatasetNarrator.Narrative narrative;
        Loaded(DuckDBEngine engine, DatasetContext context) { this.engine = engine; this.context = context; this.profile = context.profile(); }
        @Override public String toString() { return engine.dataset().name(); }
    }
    @FXML private void initialize() {
        datasetPicker.setOnAction(event -> { if (!busy.isVisible()) select(datasetPicker.getValue()); });
        question.setTextFormatter(new TextFormatter<String>(change -> change.getControlNewText().length() <= 1500 ? change : null));
        question.setOnKeyPressed(event -> { if (event.getCode() == javafx.scene.input.KeyCode.ENTER && event.isControlDown()) { send(); event.consume(); } });
        studioContent.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_MOVED, event -> {
            var point = heroPane.sceneToLocal(event.getSceneX(), event.getSceneY());
            insightField.pointer(point.getX() / Math.max(1, heroPane.getWidth()) * 2 - 1, point.getY() / Math.max(1, heroPane.getHeight()) * 2 - 1);
        });
        studioContent.setOnMouseExited(event -> insightField.pointer(0, 0));
        studioContent.setOnDragOver(event -> {
            if (!busy.isVisible() && event.getDragboard().hasFiles()
                    && event.getDragboard().getFiles().size() == 1
                    && event.getDragboard().getFiles().getFirst().getName().toLowerCase(Locale.ROOT).endsWith(".csv"))
                event.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
            event.consume();
        });
        studioContent.setOnDragDropped(event -> {
            boolean accepted = !busy.isVisible() && event.getDragboard().hasFiles() && event.getDragboard().getFiles().size() == 1
                    && event.getDragboard().getFiles().getFirst().getName().toLowerCase(Locale.ROOT).endsWith(".csv");
            if (accepted) importPath(event.getDragboard().getFiles().getFirst().toPath());
            event.setDropCompleted(accepted); event.consume();
        });
        chartCards.widthProperty().addListener((o, old, width) -> resizeGrid(width.doubleValue()));
        for (Button button : List.of(importButton, demoButton, sendButton, exportButton, suggestion)) {
            button.setOnMouseEntered(e -> animateButton(button, 1.025));
            button.setOnMouseExited(e -> animateButton(button, 1));
        }
    }
    public void configure(Main app, Account account) {
        this.app = app; sidebarName.setText(account.username()); sidebarEmail.setText(account.email());
        reducedMotion.selectedProperty().bindBidirectional(app.reducedMotionProperty());
        insightField.reducedMotionProperty().bind(app.reducedMotionProperty());
    }
    private void animateButton(Button button, double scale) {
        if (reducedMotion.isSelected()) return;
        ScaleTransition animation = new ScaleTransition(Duration.millis(140), button);
        animation.setToX(scale); animation.setToY(scale); animation.play();
    }
    private void resizeGrid(double width) {
        int columns = width >= 780 ? 2 : 1;
        chartCards.setPrefColumns(columns); chartCards.setPrefTileWidth(Math.max(300, Math.floor((width - (columns - 1) * 14 - 3) / columns)));
        tabs.setPrefHeight(Math.max(430, Math.ceil(chartCards.getChildren().size() / (double)columns) * 475 + 70));
    }
    @FXML private void importCsv() {
        if (busy.isVisible()) return;
        FileChooser chooser = new FileChooser(); chooser.setTitle("Import CSV dataset");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv", "*.CSV"));
        File file = chooser.showOpenDialog(importButton.getScene().getWindow());
        if (file != null) importPath(file.toPath());
    }
    /** Also used by UI integration tests to exercise the real import path. */
    public void importPath(Path path) { load(() -> new CsvImporter().read(path)); }
    @FXML private void loadDemo() {
        load(() -> { try (var reader = new InputStreamReader(getClass().getResourceAsStream("/com/datasage/datasets/demo-sales.csv"), StandardCharsets.UTF_8)) {
            return new CsvImporter().read(reader, "Demo sales (synthetic)");
        } });
    }
    private void load(Callable<Dataset> read) {
        if (busy.isVisible() || disposed) return;
        if (datasetPicker.getItems().size() >= 3) { status.setText("This demo holds up to three datasets per session. Sign out to clear them."); return; }
        run("Importing and profiling CSV…", () -> {
            var engine = new DuckDBEngine(read.call()); openedEngines.add(engine);
            try {
                var context = new DatasetContext(engine); context.seedOverview();
                var loaded = new Loaded(engine, context);
                loaded.results.addAll(context.results().values());
                if (disposed || Thread.currentThread().isInterrupted()) { engine.close(); throw new InterruptedException(); }
                return loaded;
            } catch (Exception ex) { engine.close(); openedEngines.remove(engine); throw ex; }
        }, loaded -> {
            datasetPicker.getItems().add(loaded); datasetPicker.setValue(loaded); select(loaded);
            tabs.getSelectionModel().select(chartsTab); reveal(resultsSection);
            status.setText("Your visual overview is ready. Explore the charts below, or ask a question.");
            if (automaticAnalysis) describe();
            else status.setText("Local profiling and charts are ready. Set AI_PROVIDER and its GEMINI_API_KEY or GROQ_API_KEY, then restart to enable automatic AI analysis.");
        });
    }
    private void select(Loaded loaded) {
        if (loaded == null) return; current = loaded; var data = loaded.engine.dataset();
        datasetInfo.setText(data.name() + " · " + loaded.context.quality().get("rows") + " rows · " + data.columns().size() + " columns");
        List<Map<String,Object>> rows = new ArrayList<>();
        for (var row : data.rows().stream().limit(200).toList()) {
            Map<String,Object> values = new LinkedHashMap<>(); for (int i = 0; i < row.size(); i++) values.put(data.columns().get(i).name(), row.get(i)); rows.add(values);
        }
        table(preview, data.columns().stream().map(ColumnMetadata::name).toList(), rows);
        table(statistics, List.of("column", "type", "role", "missing", "missing_percent", "distinct_values", "min", "max", "mean", "median", "q1", "q3", "iqr", "stddev", "variance", "potential_outliers", "first_date", "last_date"), loaded.profile);
        clearCharts(); for (var result : loaded.results) display(result);
        messages.getChildren().clear();
        setShown(datasetStrip, true); setShown(metricStrip, true); setShown(resultsSection, true); setShown(narrativeBox, true);
        renderMetrics(loaded); renderNarrative(loaded);
        for (var message : loaded.conversation) addBubble(message[0], message[1]);
        sendButton.setDisable(false); exportButton.setDisable(false);
    }
    @FXML private void send() {
        if (current == null || busy.isVisible() || disposed || question.getText().isBlank()) return;
        String text = question.getText().strip(); question.clear(); Loaded selected = current;
        selected.conversation.add(new String[]{"You", text}); addBubble("You", text);
        analyse(selected, text, false, 0);
    }
    @FXML private void describe() {
        if (current == null) { status.setText("Import a CSV using Attach CSV to start analysis."); return; }
        if (busy.isVisible()) return;
        analyse(current, "Perform a comprehensive exploratory analysis of the active dataset, investigate quality, request useful calculations, interpret the charts and write the full analytical report.", true, 0);
    }
    private void analyse(Loaded selected, String text, boolean initial, int approvalRounds) {
        run("Preparing the active dataset context…", () -> new AnalysisWorkflow(clientFactory.get()).run(selected.context, text, initial,
            notice -> Platform.runLater(() -> { if (!disposed && current == selected) status.setText(notice); })), outcome -> {
            if (current != selected) return;
            if (!outcome.approvals().isEmpty()) {
                if (approvalRounds >= 2) { status.setText("Cleaning approval limit reached. Your data is preserved; ask a focused follow-up."); return; }
                var approval = outcome.approvals().getFirst();
                Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, approval.reason(), ButtonType.YES, ButtonType.NO);
                dialog.setHeaderText("Approve duplicate removal from the working dataset?");
                dialog.initOwner(importButton.getScene().getWindow());
                boolean approved = dialog.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
                run(approved ? "Applying approved cleaning to the working copy…" : "Recording your cleaning decision…", () -> {
                    selected.context.resolveDuplicates(approval.operationId(), approved); return true;
                }, done -> {
                    selected.profile = selected.context.profile(); selected.results.clear(); selected.results.addAll(selected.context.results().values());
                    selected.analysis = null; selected.interpretations.clear(); select(selected);
                    analyse(selected, text, initial, approvalRounds+1);
                });
                return;
            }
            if (initial || selected.analysis == null) selected.analysis = outcome;
            selected.profile = selected.context.profile();
            if (initial) { selected.results.clear(); selected.interpretations.clear(); clearCharts(); }
            for (var chart : outcome.charts()) {
                selected.results.remove(chart.result());
                if (selected.results.size() >= 12) selected.interpretations.remove(selected.results.removeFirst());
                selected.results.add(chart.result()); selected.interpretations.put(chart.result(), chart);
            }
            clearCharts(); for (var result : selected.results) display(result);
            renderMetrics(selected); renderNarrative(selected);
            selected.questions.add(text);
            String answer = initial ? "The analytical report and interpreted charts are ready below." : outcome.report().stream().map(AnalysisWorkflow.Section::text).collect(java.util.stream.Collectors.joining("\n\n"));
            selected.conversation.add(new String[]{"Assistant", answer}); addBubble("Assistant", answer);
            status.setText(outcome.message()); tabs.getSelectionModel().select(chartsTab); reveal(narrativeBox);
        });
    }
    @FXML private void buildOverview() {
        if (current == null) { status.setText("Attach a CSV to build a visual overview, or try the demo."); return; }
        if (busy.isVisible()) return;
        if (current.results.size() >= 12) { status.setText("Start a new conversation to make room for more charts."); return; }
        Loaded selected = current;
        run("Finding useful perspectives in your dataset…", () -> {
            var results = new DashboardPlanner().create(selected.engine);
            for (var result : results) selected.context.addResult("local_"+UUID.randomUUID().toString().replace("-", ""), result);
            return results;
        }, results -> {
            for (var result : results) if (selected.results.size() < 12) { selected.results.add(result); display(result); }
            tabs.getSelectionModel().select(chartsTab); reveal(resultsSection);
            status.setText("Your overview is ready. Each chart is a different view of the same data.");
        });
    }
    @FXML private void showQuality() {
        if (current == null) { status.setText("Import a CSV to inspect missing values and column statistics."); return; }
        tabs.getSelectionModel().select(statisticsTab); reveal(resultsSection);
    }
    private void renderMetrics(Loaded loaded) {
        metricStrip.getChildren().clear();
        long missing = loaded.profile.stream().mapToLong(p -> ((Number)p.get("missing")).longValue()).sum();
        long numeric = loaded.engine.dataset().columns().stream().filter(DuckDBEngine::measurement).count();
        String[][] stats = {{String.valueOf(loaded.context.quality().get("rows")), "ROWS EXPLORED"},
            {String.valueOf(loaded.engine.dataset().columns().size()), "COLUMNS"}, {String.valueOf(numeric), "NUMERIC FEATURES"}, {String.valueOf(missing), "MISSING CELLS"}};
        for (var stat : stats) {
            VBox box = new VBox(6); box.getStyleClass().add("studio-stat"); HBox.setHgrow(box, Priority.ALWAYS); box.setMaxWidth(Double.MAX_VALUE);
            Label value = new Label(stat[0]); value.getStyleClass().add("studio-stat-value");
            Label label = new Label(stat[1]); label.getStyleClass().add("studio-stat-label"); box.getChildren().addAll(value, label); metricStrip.getChildren().add(box);
        }
    }
    private void renderNarrative(Loaded loaded) {
        narrativeBox.getChildren().clear();
        if (loaded.analysis != null) {
            Label heading = new Label("Analytical report"); heading.getStyleClass().add("studio-narrative-title"); narrativeBox.getChildren().add(heading);
            for (var section : loaded.analysis.report()) {
                Label title = new Label(section.title()); title.getStyleClass().add("card-title"); narrativeBox.getChildren().add(title);
                prose(section.text());
                String support = section.evidence().stream().map(f -> f.label()+": "+format(f.value())).collect(java.util.stream.Collectors.joining(" · "));
                Label evidence = new Label(support); evidence.setWrapText(true); evidence.getStyleClass().add("studio-evidence");
                TitledPane detail = new TitledPane("Supporting calculated facts", evidence); detail.setExpanded(false); detail.setAnimated(false); narrativeBox.getChildren().add(detail);
            }
            for (String warning : loaded.analysis.warnings()) prose(warning);
            for (String prompt : loaded.analysis.questions()) {
                Button button = new Button(prompt); button.getStyleClass().add("studio-chip"); button.setWrapText(true);
                button.setOnAction(e -> { question.setText(prompt); showAssistant(); }); narrativeBox.getChildren().add(button);
            }
            Label note = new Label("Numerical evidence is calculated locally. AI interpretations require review; evidence references do not establish causality.");
            note.setWrapText(true); note.getStyleClass().add("studio-small"); narrativeBox.getChildren().add(note);
            return;
        }
        Label title = new Label(loaded.narrative == null ? "Your dataset, at a glance" : "✦  The story in your data");
        title.getStyleClass().add("studio-narrative-title"); narrativeBox.getChildren().add(title);
        if (loaded.narrative == null) {
            var data = loaded.engine.dataset();
            long missing = loaded.profile.stream().mapToLong(p -> ((Number)p.get("missing")).longValue()).sum();
            prose(data.rows().size() + " rows across " + data.columns().size() + " columns. " + (missing == 0 ? "No missing cells were found." : missing + " cells are missing; numeric calculations exclude them.")
                    + " The visual overview below compares categories, composition, time and numeric relationships where the available columns allow it.");
            Label hint = new Label("Local statistics are ready. AI analysis starts automatically when an AI provider is configured; Explain my dataset retries it."); hint.getStyleClass().add("studio-small"); hint.setWrapText(true); narrativeBox.getChildren().add(hint);
            return;
        }
        prose(loaded.narrative.overview());
        for (var finding : loaded.narrative.findings()) {
            prose(finding.explanation());
            Label evidence = new Label(finding.evidence().label() + "  ·  " + format(finding.evidence().value()));
            evidence.getStyleClass().add("studio-evidence"); evidence.setWrapText(true); narrativeBox.getChildren().add(evidence);
        }
        FlowPane prompts = new FlowPane(8, 8);
        for (String suggested : loaded.narrative.questions()) {
            Button button = new Button(suggested); button.getStyleClass().add("studio-chip"); button.setWrapText(true); button.setMaxWidth(420);
            button.setOnAction(event -> { question.setText(suggested); showAssistant(); }); prompts.getChildren().add(button);
        }
        narrativeBox.getChildren().add(prompts);
        Label note = new Label("AI interpretation · supporting values calculated locally · verify context before drawing conclusions");
        note.getStyleClass().add("studio-small"); note.setWrapText(true); narrativeBox.getChildren().add(note);
    }
    private void prose(String text) { Label label = new Label(text); label.setWrapText(true); label.setMaxWidth(Double.MAX_VALUE); label.getStyleClass().add("studio-prose"); narrativeBox.getChildren().add(label); }
    private void setShown(Node node, boolean visible) { node.setVisible(visible); node.setManaged(visible); }
    private void reveal(Node node) {
        Platform.runLater(() -> { if (disposed) return; studioContent.applyCss(); studioContent.layout();
            double scrollable = studioContent.getHeight() - chatScroll.getViewportBounds().getHeight();
            if (scrollable > 0) chatScroll.setVvalue(Math.min(1, Math.max(0, (node.getBoundsInParent().getMinY() - 20) / scrollable)));
        });
    }
    @FXML private void suggestChart() {
        if (current == null) { status.setText("Import a CSV or try the demo dataset first."); return; }
        var cols = current.engine.dataset().columns();
        var category = cols.stream().filter(c -> !c.sensitive() && c.type() == ColumnMetadata.Type.TEXT).findFirst();
        var number = cols.stream().filter(c -> !c.sensitive() && c.type() == ColumnMetadata.Type.NUMBER).findFirst();
        question.setText(category.isPresent() ? "Show a bar chart of " + (number.isPresent() ? "average " + number.get().name() : "row count") + " by " + category.get().name()
                : number.isPresent() ? "What is the average " + number.get().name() + "?" : "Describe this dataset"); question.requestFocus();
    }
    private void display(AnalysisResult result) {
        VBox card = new VBox(10); card.getStyleClass().add("studio-chart-card"); card.setMinWidth(0); card.setPrefWidth(400); card.setMaxWidth(Double.MAX_VALUE); card.setMinHeight(460);
        // Titles are neutral local labels, not AI-written numerical claims.
        String operation = switch (result.plan().aggregation()) {
            case "AVG" -> "Average"; case "COUNT" -> "Row count"; case "SUM" -> "Total";
            case "MEDIAN" -> "Median"; case "STDDEV_SAMP" -> "Standard deviation"; case "VAR_SAMP" -> "Variance";
            case "CORR" -> "Correlation"; case "NONE" -> "Relationship:"; default -> result.plan().aggregation();
        };
        boolean profile = result.plan().intent().equals("profile");
        Label title = new Label(profile ? result.plan().title() : result.plan().intent().equals("summary") ? "Dataset summary" : operation + " "
                + (result.plan().metric().equals("*") ? "" : result.plan().metric())
                + (result.plan().groupBy().isEmpty() ? "" : (result.plan().aggregation().equals("NONE") ? " vs " : " by ") + result.plan().groupBy()));
        title.getStyleClass().add("card-title"); title.setWrapText(true); card.getChildren().add(title);
        if (current != null) {
            Optional.ofNullable(current.interpretations.get(result)).ifPresent(chart -> {
                title.setText(chart.title());
                Label interpretation = new Label(chart.purpose()+"\n\n"+chart.interpretation()+"\n\nLimitations: "+chart.limitations());
                interpretation.setWrapText(true);
                TitledPane details = new TitledPane("Interpretation and analytical purpose", interpretation);
                details.setExpanded(false); details.setAnimated(false); card.getChildren().add(details);
            });
        }
        Label description = new Label(result.explanation()); description.setWrapText(true); description.getStyleClass().add("muted"); card.getChildren().add(description);
        if (!result.rows().isEmpty() && !Set.of("table", "kpi").contains(result.plan().chartType()) && (profile || result.plan().intent().equals("chart"))) {
            WebView view = new ChartRenderer().render(result); view.setMinWidth(0); view.setPrefWidth(380); view.setPrefHeight(285); view.setMinHeight(260); charts.add(view); card.getChildren().add(view);
        }
        if (result.plan().chartType().equals("kpi") && !result.rows().isEmpty()) {
            Label value = new Label(format(result.rows().getFirst().get("value"))); value.getStyleClass().add("metric"); card.getChildren().add(value);
        }
        if (!result.rows().isEmpty()) {
            TableView<Map<String,Object>> values = new TableView<>(); table(values, result.columns(), result.rows());
            values.setMinWidth(0); values.setPrefWidth(380); values.setPrefHeight(Math.min(220, 65 + result.rows().size() * 28));
            TitledPane details = new TitledPane("View calculated data · " + result.rows().size() + " rows", values);
            details.setExpanded(false); details.setAnimated(false); card.getChildren().add(details);
        }
        chartCards.getChildren().add(card); resizeGrid(chartCards.getWidth());
    }
    private void table(TableView<Map<String,Object>> view, List<String> names, List<Map<String,Object>> rows) {
        view.getColumns().clear();
        for (String name : names) {
            TableColumn<Map<String,Object>,String> col = new TableColumn<>(name); col.setPrefWidth(130);
            col.setCellValueFactory(cell -> new ReadOnlyStringWrapper(format(cell.getValue().get(name)))); view.getColumns().add(col);
        }
        view.getItems().setAll(rows); view.setPlaceholder(new Label("No data to display"));
    }
    private static String format(Object value) {
        if (value == null) return "—";
        if (value instanceof Double d) return String.format(Locale.ROOT, "%.6g", d);
        return value.toString();
    }
    private void addBubble(String role, String text) {
        Label label = new Label(role + "\n" + text); label.setWrapText(true); label.setMaxWidth(Double.MAX_VALUE);
        label.getStyleClass().add(role.equals("You") ? "chat-user" : "chat-assistant"); messages.getChildren().add(label);

    }
    @FXML private void exportJson() {
        if (current == null || busy.isVisible()) return;
        FileChooser chooser = new FileChooser(); chooser.setTitle("Export local analysis"); chooser.setInitialFileName("datasage-analysis.json");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON", "*.json"));
        File target = chooser.showSaveDialog(exportButton.getScene().getWindow()); if (target == null) return;
        Loaded selected = current;
        run("Exporting analysis…", () -> {
            List<Map<String,Object>> analyses = new ArrayList<>();
            for (var result : selected.results) {
                Map<String,Object> item = new LinkedHashMap<>(); item.put("result", result);
                if (result.plan().intent().equals("chart") && !Set.of("table", "kpi").contains(result.plan().chartType())) item.put("echarts", new ChartRenderer().options(result));
                analyses.add(item);
            }
            json.writerWithDefaultPrettyPrinter().writeValue(target, Map.of("dataset", selected.toString(), "statistics", selected.profile, "analyses", analyses, "description", selected.analysis == null ? "Local overview only" : selected.analysis, "dataset_id", selected.context.id(), "quality", selected.context.quality(), "cleaning_log", selected.context.cleaningLog()));
            return true;
        }, done -> status.setText("Exported analytical results and chart configurations as JSON."));
    }
    private <T> void run(String notice, Callable<T> work, Consumer<T> success) {
        if (disposed || busy.isVisible()) return;
        setBusy(true); status.setText(notice);
        Task<T> task = new Task<>() { @Override protected T call() throws Exception { return work.call(); } }; active = task;
        task.setOnSucceeded(event -> { if (disposed) return; setBusy(false); success.accept(task.getValue()); });
        task.setOnFailed(event -> {
            if (disposed) return; setBusy(false); Throwable error = task.getException();
            while ((error instanceof ExecutionException || error instanceof CompletionException) && error.getCause() != null) error = error.getCause();
            String message = error instanceof LLMException ? error.getMessage() : error instanceof IllegalArgumentException
                    ? "Unable to complete this request. Check the CSV format, selected columns, chart type and filters. " + safeValidationMessage(error)
                    : "Unable to complete this request. Check the CSV format or connection and try again.";
            status.setText(message); addBubble("Assistant", message);
        });
        worker.execute(task);
    }
    private String safeValidationMessage(Throwable ex) {
        // Commons CSV errors may quote cell contents; display only our own validation messages.
        return ex.getStackTrace().length > 0 && ex.getStackTrace()[0].getClassName().startsWith("com.datasage.") ? Objects.toString(ex.getMessage(), "") : "";
    }
    private void setBusy(boolean value) {
        busy.setVisible(value); busy.setManaged(value); importButton.setDisable(value); demoButton.setDisable(value);
        datasetPicker.setDisable(value); sendButton.setDisable(value || current == null); exportButton.setDisable(value || current == null); question.setDisable(value);
    }
    @FXML private void newAnalysis() {
        if (busy.isVisible()) return;
        if (current == null) { question.clear(); showAssistant(); return; }
        current.results.clear(); current.questions.clear(); current.conversation.clear(); current.context.clearConversation(); current.analysis = null; current.interpretations.clear(); renderNarrative(current); clearCharts(); messages.getChildren().clear();
        addBubble("Assistant", "New analysis started. Your imported dataset is still available."); question.clear(); showAssistant();
    }
    @FXML private void showDatasets() { if (current != null) { tabs.getSelectionModel().select(previewTab); reveal(resultsSection); } else importCsv(); }
    @FXML private void showCharts() { if (current != null) { tabs.getSelectionModel().select(chartsTab); reveal(resultsSection); } else status.setText("Attach a CSV to discover its visual overview."); }
    @FXML private void showAssistant() { chatScroll.setVvalue(0); question.requestFocus(); }
    @FXML private void showHistory() { if (!messages.getChildren().isEmpty()) reveal(messages); else status.setText("Your questions and answers will appear below the dataset overview."); }
    @FXML private void settings() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "CSV limits: UTF-8, comma-separated, 20 MB, 100,000 rows, 50 columns. Blank/NULL/NA/N/A cells are missing in the working copy; originals are retained. Up to 3 datasets and 12 results per analysis. Data and history stay in memory until logout. AI receives filtered schema, category labels, aggregate facts, execution results and recent conversation, not raw rows. Duplicate removal requires approval. Set AI_PROVIDER=gemini and GEMINI_API_KEY, or AI_PROVIDER=groq and GROQ_API_KEY, then launch with ./run.sh. Private-column detection is heuristic; avoid sensitive data in questions.");
        alert.setHeaderText("Workspace settings & privacy"); alert.initOwner(importButton.getScene().getWindow()); alert.show();
    }
    @FXML private void signOut() { app.showAuth("You’ve signed out safely."); }
    private static AnalysisPlan summaryPlan() { return new AnalysisPlan("summary", "Dataset summary", "table", "", "*", "COUNT", "NONE", List.of(), "DESC", 30); }
    private void clearCharts() { for (WebView chart : charts) chart.getEngine().load(null); charts.clear(); chartCards.getChildren().clear(); }
    @Override public void dispose() {
        disposed = true; if (active != null) active.cancel(true); clearCharts(); insightField.stop();
        if (app != null) reducedMotion.selectedProperty().unbindBidirectional(app.reducedMotionProperty());
        worker.execute(() -> { for (var engine : openedEngines) try { engine.close(); } catch (Exception ignored) {} openedEngines.clear(); });
        worker.shutdown(); current = null; datasetPicker.getItems().clear(); messages.getChildren().clear();
    }
}
