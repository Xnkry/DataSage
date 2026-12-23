package com.datasage.visualization;

import com.datasage.model.AnalysisResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.scene.web.WebView;
import java.util.*;

/** Fixed ECharts options built by Java. Untrusted strings cross the bridge as data, never code. */
public final class ChartRenderer {
    private static final ObjectMapper JSON = new ObjectMapper();
    public Map<String,Object> options(AnalysisResult result) {
        String type = result.plan().chartType();
        if (!Set.of("bar", "horizontal_bar", "line", "pie", "doughnut", "scatter").contains(type))
            throw new IllegalArgumentException("This result is displayed as a table or KPI.");
        Map<String,Object> option = new LinkedHashMap<>();
        option.put("animation", false); option.put("color", List.of("#3185ff", "#16a58a", "#e9a338", "#ed765f", "#33547d"));
        option.put("backgroundColor", "#ffffff"); option.put("textStyle", Map.of("color", "#43546b", "fontFamily", "sans-serif"));
        option.put("tooltip", Map.of("trigger", "item", "renderMode", "richText", "backgroundColor", "#ffffff", "borderColor", "#dce5f1", "textStyle", Map.of("color", "#272d38")));
        option.put("grid", Map.of("left", type.equals("scatter") ? 40 : 12, "right", 28, "top", 24, "bottom", 52, "containLabel", true));
        Map<String,Object> series = new LinkedHashMap<>();
        if (type.equals("pie") || type.equals("doughnut")) {
            series.put("type", "pie"); series.put("radius", type.equals("pie") ? "65%" : List.of("38%", "65%"));
            series.put("data", result.rows().stream().map(r -> Map.of("name", Objects.toString(r.get("dimension"), "(missing)"), "value", r.get("value") == null ? 0 : r.get("value"))).toList());
            option.put("legend", Map.of("type", "scroll", "bottom", 0));
        } else if (type.equals("scatter")) {
            option.put("xAxis", Map.of("type", "value", "name", result.plan().groupBy()));
            option.put("yAxis", Map.of("type", "value", "name", result.plan().metric()));
            series.put("type", "scatter"); series.put("symbolSize", 9);
            series.put("data", result.rows().stream().map(r -> Arrays.asList(r.get("dimension"), r.get("value"))).toList());
        } else {
            var category = Map.of("type", "category", "name", result.plan().groupBy(), "data", result.rows().stream().map(r -> Objects.toString(r.get("dimension"), "(missing)")).toList(),
                    "axisLabel", Map.of("rotate", type.equals("horizontal_bar") ? 0 : 25, "width", 110, "overflow", "truncate"));
            option.put("xAxis", type.equals("horizontal_bar") ? Map.of("type", "value", "name", result.plan().metric().equals("*") ? "Rows" : result.plan().aggregation()+" "+result.plan().metric()) : category);
            option.put("yAxis", type.equals("horizontal_bar") ? category : Map.of("type", "value", "name", result.plan().metric().equals("*") ? "Rows" : result.plan().aggregation()+" "+result.plan().metric()));
            series.put("type", type.equals("line") ? "line" : "bar");
            series.put("data", result.rows().stream().map(r -> r.get("value")).toList());
            series.put("name", result.plan().intent().equals("profile") ? result.plan().title()
                    : result.plan().metric().equals("*") ? "Rows" : result.plan().aggregation() + " " + result.plan().metric());
            if (type.equals("line")) {
                series.put("areaStyle", Map.of("opacity", .09));
                series.put("symbolSize", 7);
            } else {
                series.put("barMaxWidth", 42);
                series.put("itemStyle", Map.of("borderRadius", 4));
            }
            if (result.rows().size() > 10)
            option.put("dataZoom", List.of(Map.of("type", "slider", "height", type.equals("horizontal_bar") ? "75%" : 16, "width", type.equals("horizontal_bar") ? 14 : "78%", "endValue", 9, type.equals("horizontal_bar") ? "yAxisIndex" : "xAxisIndex", 0),
                    Map.of("type", "inside", type.equals("horizontal_bar") ? "yAxisIndex" : "xAxisIndex", 0)));
        }
        for (String axis : List.of("xAxis", "yAxis")) {
            if (option.get(axis) instanceof Map<?,?> source) {
                Map<String,Object> styled = new LinkedHashMap<>(); source.forEach((k,v) -> styled.put(k.toString(), v));
                styled.put("axisLine", Map.of("lineStyle", Map.of("color", "#c0ccdc")));
                styled.put("splitLine", Map.of("lineStyle", Map.of("color", "#e9eff6")));
                styled.put("nameLocation", "middle");
                styled.put("nameGap", axis.equals("xAxis") ? 28 : 40);
                styled.put("nameTextStyle", Map.of("color", "#43546b", "width", 150, "overflow", "truncate"));
                Map<String,Object> labels = new LinkedHashMap<>();
                if (styled.get("axisLabel") instanceof Map<?,?> existing) existing.forEach((k,v) -> labels.put(k.toString(),v));
                labels.put("color", "#53657b"); labels.put("fontSize", 10); styled.put("axisLabel", labels); option.put(axis, styled);
            }
        }
        if (option.containsKey("legend")) option.put("legend", Map.of("type", "scroll", "bottom", 0, "textStyle", Map.of("color", "#43546b")));
        if (option.containsKey("legend")) {
            series.put("label", Map.of("show", false));
            series.put("center", List.of("50%", "43%"));
            series.put("itemStyle", Map.of("borderColor", "#ffffff", "borderWidth", 2));
            series.put("emphasis", Map.of("scaleSize", 6));
        }
        option.put("series", List.of(series));
        return option;
    }
    public WebView render(AnalysisResult result) {
        WebView view = new WebView(); view.setPrefHeight(340); view.setMinHeight(300); view.setContextMenuEnabled(false);
        try {
            // Base64 contains no executable markup; the local page parses this fragment strictly as JSON.
            // Initializing inside the document also avoids WebView's stalled completion callbacks with concurrent views.
            String payload = Base64.getEncoder().encodeToString(JSON.writeValueAsBytes(options(result)));
            view.getEngine().load(getClass().getResource("/com/datasage/charts/chart.html").toExternalForm() + "#" + payload);
        } catch (java.io.IOException ex) {
            throw new IllegalArgumentException("Unable to prepare chart data.");
        }
        return view;
    }
}
