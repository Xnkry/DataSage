package com.datasage.analytics;

import com.datasage.model.*;
import java.util.*;
import static com.datasage.model.ColumnMetadata.Type.*;

public final class QueryValidator {
    public static final Set<String> AGGREGATIONS = Set.of("COUNT", "SUM", "AVG", "MIN", "MAX", "MEDIAN", "STDDEV_SAMP", "VAR_SAMP", "CORR", "NONE");
    public static final Set<String> CHARTS = Set.of("bar", "horizontal_bar", "line", "pie", "doughnut", "scatter", "kpi", "table");
    public ColumnMetadata column(Dataset data, String name) {
        return data.columns().stream().filter(c -> c.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The requested column is not in this dataset."));
    }
    public void validate(Dataset data, AnalysisPlan plan) {
        if (plan == null || !Set.of("summary", "chart", "table", "clarify").contains(plan.intent())
                || plan.title() == null || plan.title().length() > 180 || plan.groupBy() == null || plan.metric() == null
                || !CHARTS.contains(plan.chartType()) || !AGGREGATIONS.contains(plan.aggregation())
                || !Set.of("NONE", "DAY", "MONTH", "YEAR").contains(plan.timeBucket())
                || !Set.of("ASC", "DESC").contains(plan.direction()) || plan.limit() < 1 || plan.limit() > 200
                || plan.filters() == null || plan.filters().size() > 8)
            throw new IllegalArgumentException("The AI returned an unsupported analysis plan. Try a simpler question.");
        if (Set.of("summary", "clarify").contains(plan.intent())) return;
        ColumnMetadata group = plan.groupBy().isEmpty() ? null : column(data, plan.groupBy());
        ColumnMetadata metric = plan.metric().equals("*") ? null : column(data, plan.metric());
        if (!plan.aggregation().equals("COUNT") && (metric == null || metric.type() != NUMBER))
            throw new IllegalArgumentException("This calculation requires a numeric column.");
        if (!plan.timeBucket().equals("NONE") && (group == null || group.type() != DATE))
            throw new IllegalArgumentException("Time grouping requires an ISO date column.");
        if (plan.aggregation().equals("NONE") && (!plan.chartType().equals("scatter") || group == null || group.type() != NUMBER))
            throw new IllegalArgumentException("Scatter plots require two numeric columns.");
        if (plan.aggregation().equals("CORR") && (group == null || group.type() != NUMBER || !Set.of("kpi", "table").contains(plan.chartType())))
            throw new IllegalArgumentException("Correlation requires two numeric columns and a KPI or table.");
        if (plan.chartType().equals("scatter") && !plan.aggregation().equals("NONE"))
            throw new IllegalArgumentException("Scatter plots must use raw numeric pairs.");
        if (group == null && !Set.of("kpi", "table").contains(plan.chartType()))
            throw new IllegalArgumentException("Choose a grouping column for this chart.");
        if (plan.chartType().equals("kpi") && group != null && !plan.aggregation().equals("CORR"))
            throw new IllegalArgumentException("A KPI must have a single overall result.");
        if (plan.chartType().equals("line") && group != null && group.type() != DATE && !DuckDBEngine.measurement(group))
            throw new IllegalArgumentException("Line charts require time or an ordered numeric measurement.");
        if (Set.of("pie", "doughnut").contains(plan.chartType()) && !Set.of("COUNT", "SUM").contains(plan.aggregation()))
            throw new IllegalArgumentException("Parts-of-whole charts require counts or additive totals.");
        for (var filter : plan.filters()) {
            if (filter == null || filter.value() == null || filter.value().length() > 200
                    || !Set.of("EQ", "NE", "GT", "GE", "LT", "LE", "IS_NULL", "NOT_NULL").contains(filter.operator()))
                throw new IllegalArgumentException("Unsupported filter.");
            var col = column(data, filter.column());
            if (!Set.of("IS_NULL", "NOT_NULL").contains(filter.operator())) typedValue(col, filter.value());
        }
    }
    public static Object typedValue(ColumnMetadata col, String value) {
        try {
            return switch (col.type()) {
                case NUMBER -> { double number = Double.parseDouble(value); if (!Double.isFinite(number)) throw new IllegalArgumentException(); yield number; }
                case BOOLEAN -> { if (!Set.of("true", "false").contains(value.toLowerCase(Locale.ROOT))) throw new IllegalArgumentException(); yield Boolean.parseBoolean(value); }
                case DATE -> java.sql.Date.valueOf(java.time.LocalDate.parse(value));
                case TEXT -> value;
            };
        } catch (RuntimeException ex) { throw new IllegalArgumentException("A filter value does not match its column type."); }
    }
}
