package com.datasage.controller;

import com.datasage.Main;
import com.datasage.auth.Account;
import javafx.animation.*;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.*;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import java.util.Locale;

public final class DashboardController implements ViewController {
    @FXML private Label sidebarName, sidebarEmail, avatar, greeting;
    @FXML private CheckBox reducedMotion;
    @FXML private ComboBox<String> period;
    @FXML private LineChart<String, Number> customerChart;
    @FXML private StackedBarChart<String, Number> trafficChart;
    @FXML private PieChart deviceChart;
    @FXML private TableView<Dataset> datasetTable;
    @FXML private TableColumn<Dataset, String> nameColumn, rowsColumn, sourceColumn;
    @FXML private TextField search;
    @FXML private ScrollPane scroll;
    @FXML private VBox datasets;
    private Main app;
    private ParallelTransition entrance;
    public record Dataset(String name, String rows, String source) {}
    @FXML private void initialize() {
        period.getItems().setAll("Last 28 days", "Last 7 days"); period.getSelectionModel().selectFirst();
        period.setOnAction(event -> updateCharts());
        deviceChart.setData(FXCollections.observableArrayList(new PieChart.Data("Desktop", 94.9), new PieChart.Data("Mobile", 4.8), new PieChart.Data("Tablet", .3)));
        for (PieChart.Data slice : deviceChart.getData()) {
            slice.nodeProperty().addListener((obs, old, node) -> { if (node != null) Tooltip.install(node, new Tooltip(slice.getName() + ": " + slice.getPieValue() + "%")); });
            if (slice.getNode() != null) Tooltip.install(slice.getNode(), new Tooltip(slice.getName() + ": " + slice.getPieValue() + "%"));
        }
        nameColumn.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().name()));
        rowsColumn.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().rows()));
        sourceColumn.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().source()));
        FilteredList<Dataset> filtered = new FilteredList<>(FXCollections.observableArrayList(
                new Dataset("Customer activity", "1,509", "Illustrative sample"),
                new Dataset("Traffic channels", "7 days", "Illustrative sample"),
                new Dataset("Device distribution", "3 categories", "Illustrative sample")));
        datasetTable.setItems(filtered); datasetTable.setPlaceholder(new Label("No matching sample datasets"));
        datasetTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        search.textProperty().addListener((obs, old, value) -> filtered.setPredicate(row -> row.name().toLowerCase(Locale.ROOT).contains(value.strip().toLowerCase(Locale.ROOT))));
        updateCharts();
    }
    public void configure(Main app, Account account) {
        this.app = app;
        sidebarName.setText(account.username()); sidebarEmail.setText(account.email());
        avatar.setText(account.username().substring(0, 1).toUpperCase(Locale.ROOT));
        greeting.setText("Welcome back, " + account.username() + ". Here’s the bigger picture.");
        reducedMotion.selectedProperty().bindBidirectional(app.reducedMotionProperty());
        reducedMotion.selectedProperty().addListener((obs, old, reduced) -> {
            if (reduced && entrance != null) { entrance.stop(); restoreCharts(); }
        });
        animateCharts();
    }
    private void updateCharts() {
        int[] values = period.getSelectionModel().getSelectedIndex() == 1
                ? new int[]{640, 980, 760, 1280, 1100, 1720, 1509}
                : new int[]{700,530,440,650,1280,900,780,1100,1700,1720,1100,980,940,520,500,1100,1300,1190,1080,1200,1810,1900,1700,1250,650,1100,1300,1509};
        XYChart.Series<String, Number> customers = new XYChart.Series<>();
        for (int i=0;i<values.length;i++) customers.getData().add(new XYChart.Data<>(String.valueOf(i+1), values[i]));
        customerChart.getData().setAll(java.util.List.of(customers));
        ((CategoryAxis) customerChart.getXAxis()).setLabel("Day of selected period");
        trafficChart.getData().clear();
        String[] names = {"Direct", "Search", "Social", "Other"};
        int[][] amounts = {{26,20,9,14,24,16,17},{2,4,6,5,3,4,2},{2,3,2,3,4,4,3},{3,2,4,4,2,1,1}};
        for (int seriesIndex=0;seriesIndex<4;seriesIndex++) {
            XYChart.Series<String, Number> channel = new XYChart.Series<>(); channel.setName(names[seriesIndex]);
            for(int day=0;day<7;day++) channel.getData().add(new XYChart.Data<>(String.valueOf(day+1), amounts[seriesIndex][day] * (values.length == 7 ? 1 : 4)));
            trafficChart.getData().add(channel);
        }
        trafficChart.getXAxis().setLabel(values.length == 7 ? "Day" : "4-day interval");
        animateCharts();
    }
    private void animateCharts() {
        if (entrance != null) entrance.stop(); restoreCharts();
        if (app == null || app.reducedMotionProperty().get()) return;
        entrance = new ParallelTransition();
        for (javafx.scene.Node node : java.util.List.of(customerChart, trafficChart, deviceChart)) {
            FadeTransition fade = new FadeTransition(Duration.millis(550), node); fade.setFromValue(.25); fade.setToValue(1);
            TranslateTransition slide = new TranslateTransition(Duration.millis(550), node); slide.setFromY(9); slide.setToY(0); slide.setInterpolator(Interpolator.EASE_OUT);
            entrance.getChildren().addAll(fade, slide);
        }
        entrance.play();
    }
    private void restoreCharts() { for (javafx.scene.Node node : java.util.List.of(customerChart, trafficChart, deviceChart)) { node.setOpacity(1); node.setTranslateY(0); } }
    @FXML private void signOut() { app.showAuth("You’ve signed out safely."); }
    @FXML private void overview() { scroll.setVvalue(0); }
    @FXML private void showDatasets() { scroll.setVvalue(1); search.requestFocus(); }
    @Override public void dispose() {
        if (entrance != null) entrance.stop();
        if (app != null) reducedMotion.selectedProperty().unbindBidirectional(app.reducedMotionProperty());
    }
}
