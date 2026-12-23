package com.datasage.analytics;

import com.datasage.model.*;
import java.sql.SQLException;
import java.util.*;

/** Fast local starting views; the autonomous workflow adds domain-specific comparisons. */
public final class DashboardPlanner {
    public List<AnalysisResult> create(DuckDBEngine engine) throws SQLException {
        var data = engine.dataset(); var profile = engine.profile();
        var numeric = data.columns().stream().filter(DuckDBEngine::measurement).toList();
        var category = data.columns().stream().filter(c -> !c.sensitive() && (c.type() == ColumnMetadata.Type.TEXT || c.type() == ColumnMetadata.Type.BOOLEAN))
            .filter(c -> profile.stream().anyMatch(p -> c.name().equals(p.get("column"))
                && ((Number)p.get("distinct_values")).longValue() > 1 && ((Number)p.get("distinct_values")).longValue() <= 30)).toList();
        var dates = data.columns().stream().filter(c -> !c.sensitive() && c.type() == ColumnMetadata.Type.DATE).toList();
        List<AnalysisResult> results = new ArrayList<>();
        if (!category.isEmpty()) {
            String group = category.getFirst().name();
            if (!numeric.isEmpty()) results.add(engine.analyze(plan("bar", group, numeric.getFirst().name(), "AVG", "NONE")));
            long groups = profile.stream().filter(p -> group.equals(p.get("column")))
                .mapToLong(p -> ((Number)p.get("distinct_values")).longValue()).findFirst().orElseThrow();
            results.add(engine.analyze(plan(groups <= 6 ? "doughnut" : "horizontal_bar", group, "*", "COUNT", "NONE")));
        }
        if (!dates.isEmpty()) results.add(engine.analyze(plan("line", dates.getFirst().name(), numeric.isEmpty() ? "*" : numeric.getFirst().name(), numeric.isEmpty() ? "COUNT" : "AVG", "MONTH")));
        if (numeric.size() >= 2) results.add(engine.analyze(plan("scatter", numeric.getFirst().name(), numeric.get(1).name(), "NONE", "NONE")));
        for (var column : numeric.stream().limit(2).toList()) results.add(engine.histogram(column.name()));
        if (category.size() >= 2 && results.size() < 6) results.add(engine.analyze(plan("horizontal_bar", category.get(1).name(), "*", "COUNT", "NONE")));
        results.removeIf(r -> r.rows().stream().noneMatch(row -> row.get("value") instanceof Number));
        long missing = profile.stream().mapToLong(p -> ((Number)p.get("missing")).longValue()).sum();
        if (missing > 0 || results.isEmpty()) {
            long total = engine.rowCount() * profile.size();
            var plan = new AnalysisPlan("profile", "Cell completeness", "doughnut", "", "*", "COUNT", "NONE", List.of(), "DESC", 2);
            results.add(new AnalysisResult(plan, List.of("dimension", "value"),
                List.of(Map.of("dimension", "Present", "value", total-missing), Map.of("dimension", "Missing", "value", missing)),
                "Working-copy completeness across all cells. Completeness does not establish validity or representativeness."));
        }
        return results;
    }
    private AnalysisPlan plan(String chart, String group, String metric, String aggregation, String time) {
        return new AnalysisPlan("chart", "Exploratory overview", chart, group, metric, aggregation, time, List.of(), "DESC", chart.equals("scatter") ? 200 : 30);
    }
}
