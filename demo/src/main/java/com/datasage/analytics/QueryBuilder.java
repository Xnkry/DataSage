package com.datasage.analytics;

import com.datasage.model.*;
import java.util.*;

public final class QueryBuilder {
    public record Query(String sql, List<Object> parameters) {}
    public static String quote(String name) { return "\"" + name.replace("\"", "\"\"") + "\""; }
    public Query build(Dataset data, AnalysisPlan plan) {
        QueryValidator validator = new QueryValidator(); validator.validate(data, plan);
        if (Set.of("summary", "clarify").contains(plan.intent())) throw new IllegalArgumentException("This plan does not execute SQL.");
        String group = plan.groupBy().isEmpty() ? "" : quote(plan.groupBy());
        if (!plan.timeBucket().equals("NONE")) {
            String pattern = switch (plan.timeBucket()) { case "YEAR" -> "%Y"; case "MONTH" -> "%Y-%m"; default -> "%Y-%m-%d"; };
            group = "strftime(" + group + ", '" + pattern + "')";
        }
        String metric = plan.metric().equals("*") ? "*" : quote(plan.metric());
        boolean raw = plan.aggregation().equals("NONE"), correlation = plan.aggregation().equals("CORR");
        String value = raw ? metric : correlation ? "corr(" + group + "," + metric + ")" : plan.aggregation() + "(" + metric + ")";
        String dimension = group.isEmpty() || correlation ? "'Overall'" : group;
        List<Object> parameters = new ArrayList<>();
        List<String> filters = new ArrayList<>();
        Map<String,String> ops = Map.of("EQ", "=", "NE", "<>", "GT", ">", "GE", ">=", "LT", "<", "LE", "<=");
        for (var filter : plan.filters()) {
            String col = quote(filter.column());
            if (filter.operator().equals("IS_NULL")) filters.add(col + " IS NULL");
            else if (filter.operator().equals("NOT_NULL")) filters.add(col + " IS NOT NULL");
            else { filters.add(col + " " + ops.get(filter.operator()) + " ?"); parameters.add(QueryValidator.typedValue(validator.column(data, filter.column()), filter.value())); }
        }
        if (raw) { filters.add(group + " IS NOT NULL"); filters.add(metric + " IS NOT NULL"); }
        String sql = "SELECT " + dimension + " AS dimension, " + value + " AS value FROM dataset"
                + (filters.isEmpty() ? "" : " WHERE " + String.join(" AND ", filters))
                + (!raw && !correlation && !group.isEmpty() ? " GROUP BY " + group : "")
                + " ORDER BY " + (plan.chartType().equals("line") || raw ? "dimension ASC" : "value " + plan.direction() + " NULLS LAST, dimension ASC")
                + " LIMIT " + plan.limit();
        return new Query(sql, List.copyOf(parameters));
    }
}
