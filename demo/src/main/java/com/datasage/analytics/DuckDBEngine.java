package com.datasage.analytics;

import com.datasage.model.*;
import java.sql.*;
import java.util.*;
import static com.datasage.analytics.QueryBuilder.quote;

/** An isolated in-memory database. No MariaDB connection or user-supplied SQL enters this class. */
public final class DuckDBEngine implements AutoCloseable {
    private final Connection connection;
    private final Dataset dataset;
    private final String id = UUID.randomUUID().toString();
    private final Map<String,Map<String,Object>> importQuality = new LinkedHashMap<>();
    public DuckDBEngine(Dataset dataset) throws SQLException {
        this.dataset = dataset; connection = DriverManager.getConnection("jdbc:duckdb:");
        try {
            // Match Java's Unicode-aware strip/isBlank rules exactly when logging normalization.
            for (int index=0;index<dataset.columns().size();index++) {
                long trimmed=0, empty=0, tokens=0;
                for (var row : dataset.rows()) {
                    String raw = row.get(index);
                    if (!raw.equals(raw.strip())) trimmed++;
                    if (raw.isBlank()) empty++;
                    else if (CsvImporter.missing(raw)) tokens++;
                }
                importQuality.put(dataset.columns().get(index).name(), Map.of("trimmed_records",trimmed,"empty_strings",empty,"missing_tokens",tokens));
            }
            try (Statement s = connection.createStatement()) {
                s.execute("SET memory_limit='256MB'"); s.execute("SET threads=2");
                s.execute("SET enable_external_access=false");
                String columns = dataset.columns().stream().map(c -> quote(c.name()) + " " + switch (c.type()) {
                    case NUMBER -> "DOUBLE"; case BOOLEAN -> "BOOLEAN"; case DATE -> "DATE"; case TEXT -> "VARCHAR";
                }).collect(java.util.stream.Collectors.joining(","));
                s.execute("CREATE TABLE dataset (" + columns + ")");
                s.execute("CREATE TABLE original_dataset (" + dataset.columns().stream().map(c -> quote(c.name()) + " VARCHAR").collect(java.util.stream.Collectors.joining(",")) + ")");
            }
            connection.setAutoCommit(false);
            String placeholders = String.join(",", Collections.nCopies(dataset.columns().size(), "?"));
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO dataset VALUES (" + placeholders + ")");
                 PreparedStatement original = connection.prepareStatement("INSERT INTO original_dataset VALUES (" + placeholders + ")")) {
                int batch = 0;
                for (var row : dataset.rows()) {
                    if (Thread.currentThread().isInterrupted()) throw new SQLException("Import cancelled.");
                    for (int i = 0; i < row.size(); i++) {
                        original.setString(i + 1, row.get(i));
                        insert.setObject(i + 1, CsvImporter.missing(row.get(i)) ? null : QueryValidator.typedValue(dataset.columns().get(i), row.get(i).strip()));
                    }
                    insert.addBatch(); original.addBatch();
                    if (++batch % 500 == 0) { insert.executeBatch(); original.executeBatch(); }
                }
                insert.executeBatch(); original.executeBatch();
            }
            connection.commit(); connection.setAutoCommit(true);
        } catch (SQLException | RuntimeException ex) { connection.close(); throw ex; }
    }
    public Dataset dataset() { return dataset; }
    public String id() { return id; }
    public synchronized long rowCount() throws SQLException { return ((Number)query("SELECT count(*) AS n FROM dataset").getFirst().get("n")).longValue(); }
    public synchronized Map<String,Object> quality() throws SQLException {
        var result = new LinkedHashMap<String,Object>(query("SELECT count(*) AS rows FROM dataset").getFirst());
        result.put("columns", dataset.columns().size());
        result.put("duplicate_records", query("SELECT (SELECT count(*) FROM dataset)-count(*) AS n FROM (SELECT DISTINCT * FROM dataset)").getFirst().get("n"));
        result.put("original_rows", dataset.rows().size());
        result.put("original_duplicate_records", query("SELECT (SELECT count(*) FROM original_dataset)-count(*) AS n FROM (SELECT DISTINCT * FROM original_dataset)").getFirst().get("n"));
        return result;
    }
    public static boolean measurement(ColumnMetadata col) {
        return col.type() == ColumnMetadata.Type.NUMBER && !col.sensitive()
            && !col.name().toLowerCase(Locale.ROOT).matches(".*(^|[ _])(id|code|zip|postal|identifier)($|[ _]).*");
    }
    public synchronized List<Map<String,Object>> profile() throws SQLException {
        List<Map<String,Object>> output = new ArrayList<>();
        for (var col : dataset.columns()) {
            String c = quote(col.name());
            String query = "SELECT count(*)-count(" + c + ") AS missing, count(DISTINCT " + c + ") AS distinct_values";
            query += ", 100.0*(count(*)-count("+c+"))/nullif(count(*),0) AS missing_percent";
            if (col.type() == ColumnMetadata.Type.NUMBER) query += ", min("+c+") AS min, max("+c+") AS max, avg("+c+") AS mean, median("+c+") AS median, stddev_samp("+c+") AS stddev, var_samp("+c+") AS variance, quantile_cont("+c+",0.25) AS q1, quantile_cont("+c+",0.75) AS q3, skewness("+c+") AS skewness";
            if (col.type() == ColumnMetadata.Type.DATE) query += ", min("+c+") AS first_date, max("+c+") AS last_date";
            var row = execute(new QueryBuilder.Query(query + " FROM dataset", List.of())).getFirst();
            var values = new LinkedHashMap<String,Object>(); values.put("column", col.name()); values.put("type", col.type().name()); values.putAll(row);
            values.put("role", measurement(col) ? "measurement" : col.type() == ColumnMetadata.Type.NUMBER ? "possible_identifier" : col.type() == ColumnMetadata.Type.DATE ? "temporal" : "categorical_or_text");
            values.put("dominant_percent", query("SELECT max(n)*100.0/(SELECT count(*) FROM dataset) AS p FROM (SELECT count(*) AS n FROM dataset GROUP BY "+c+")").getFirst().get("p"));
            values.put("constant", ((Number)row.get("distinct_values")).longValue() <= 1);
            values.put("high_cardinality", ((Number)row.get("distinct_values")).longValue() > 30);
            if (col.type() == ColumnMetadata.Type.NUMBER) {
                values.putAll(query("WITH q AS (SELECT quantile_cont("+c+",0.25) a, quantile_cont("+c+",0.75) b FROM dataset) SELECT max(q.b-q.a) AS iqr, count(*) FILTER (WHERE dataset."+c+"<q.a-1.5*(q.b-q.a) OR dataset."+c+">q.b+1.5*(q.b-q.a)) AS potential_outliers FROM dataset CROSS JOIN q").getFirst());
            }
            if (!col.sensitive() && (col.type() == ColumnMetadata.Type.TEXT || col.type() == ColumnMetadata.Type.BOOLEAN)) {
                values.put("frequencies", query("SELECT "+c+" AS category, count(*) AS count, 100.0*count(*)/(SELECT count(*) FROM dataset) AS percent FROM dataset GROUP BY "+c+" ORDER BY count DESC, category ASC LIMIT 10"));
                if (col.type() == ColumnMetadata.Type.TEXT) values.put("normalized_distinct_values", query("SELECT count(DISTINCT lower(trim("+c+"))) AS n FROM dataset").getFirst().get("n"));
            }
            values.putAll(importQuality.get(col.name()));
            output.add(values);
        }
        return output;
    }
    /** Only called after explicit approval; the immutable original table and CSV are retained. */
    public synchronized Map<String,Object> removeDuplicates() throws SQLException {
        long before = rowCount();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE OR REPLACE TABLE dataset AS SELECT DISTINCT * FROM dataset");
        }
        return Map.of("action", "DROP_DUPLICATES", "before_rows", before, "after_rows", rowCount(), "affected_records", before-rowCount());
    }
    public synchronized AnalysisResult histogram(String column) throws SQLException {
        var col = new QueryValidator().column(dataset, column);
        if (!measurement(col)) throw new IllegalArgumentException("A histogram requires a non-identifier numeric measurement.");
        String c = quote(column);
        var rows = query("WITH bounds AS (SELECT min("+c+") lo, max("+c+") hi FROM dataset), bins AS (SELECT CASE WHEN bounds.hi=bounds.lo THEN 0 ELSE least(9, floor((dataset."+c+"-bounds.lo)/(bounds.hi-bounds.lo)*10)) END AS bin, bounds.lo, bounds.hi FROM dataset CROSS JOIN bounds WHERE dataset."+c+" IS NOT NULL) SELECT cast(lo+bin*(hi-lo)/10 AS VARCHAR)||' to '||cast(lo+(bin+1)*(hi-lo)/10 AS VARCHAR) AS dimension, count(*) AS value FROM bins GROUP BY bin,lo,hi ORDER BY bin");
        var plan = new AnalysisPlan("profile", column + " distribution", "bar", column, "*", "COUNT", "NONE", List.of(), "ASC", 10);
        return new AnalysisResult(plan, List.of("dimension", "value"), rows, "Frequency in equal-width intervals; missing values excluded. Upper boundaries are exclusive except for the final interval. Units were not supplied.");
    }
    public synchronized AnalysisResult percentiles(String column) throws SQLException {
        var col = new QueryValidator().column(dataset, column);
        if (!measurement(col)) throw new IllegalArgumentException("Percentiles require a measurement.");
        List<Map<String,Object>> rows = new ArrayList<>();
        for (int i = 0; i <= 10; i++) rows.add(query("SELECT '"+(i*10)+"%' AS dimension, quantile_cont("+quote(column)+","+(i/10.0)+") AS value FROM dataset").getFirst());
        var plan = new AnalysisPlan("profile", column + " · percentiles", "line", "Percentile", column, "NONE", "NONE", List.of(), "ASC", 11);
        return new AnalysisResult(plan, List.of("dimension", "value"), rows, "Interpolated quantiles calculated in DuckDB; missing cells excluded.");
    }
    private List<Map<String,Object>> query(String sql) throws SQLException { return execute(new QueryBuilder.Query(sql, List.of())); }
    public synchronized AnalysisResult analyze(AnalysisPlan plan) throws SQLException {
        new QueryValidator().validate(dataset, plan);
        if (plan.intent().equals("clarify")) return new AnalysisResult(plan, List.of(), List.of(), "This question needs clarification. Ask for a statistic, comparison, trend, or chart using the displayed columns.");
        if (plan.intent().equals("summary")) {
            var rows = profile();
            return new AnalysisResult(plan, List.of("column", "type", "missing", "distinct_values", "min", "max", "mean", "median", "stddev", "variance"), rows,
                    "Dataset: " + dataset.rows().size() + " rows and " + dataset.columns().size() + " columns. Statistics below are calculated locally; standard deviation and variance use the sample formula. Blank, NULL, NA and N/A cells count as missing.");
        }
        var rows = execute(new QueryBuilder().build(dataset, plan));
        if (Set.of("pie", "doughnut").contains(plan.chartType())) {
            var fullPlan = new AnalysisPlan(plan.intent(), plan.title(), plan.chartType(), plan.groupBy(), plan.metric(), plan.aggregation(), plan.timeBucket(), plan.filters(), plan.direction(), 200);
            var all = execute(new QueryBuilder().build(dataset, fullPlan));
            if (all.size()>6 || all.size()!=rows.size()) throw new IllegalArgumentException("Parts-of-whole charts need all categories and at most six groups. Use a bar chart instead.");
            if (rows.stream().anyMatch(r -> r.get("value") instanceof Number n && n.doubleValue() < 0))
                throw new IllegalArgumentException("Pie charts cannot represent negative values. Ask for a bar chart instead.");
        }
        String explanation = rows.isEmpty() ? "No rows matched these filters." :
                "Calculated locally: " + plan.aggregation() + " of " + plan.metric() + (plan.groupBy().isBlank() ? "" : " by " + plan.groupBy())
                + ". Showing " + rows.size() + " result rows (limit " + plan.limit() + "). Null values are excluded from numeric calculations; COUNT(*) counts all matching rows.";
        if (rows.size() == 1) explanation += " Result: " + String.valueOf(rows.getFirst().get("value")) + ".";
        if (plan.chartType().equals("scatter")) explanation += " Points are the first nonmissing pairs ordered by x, not a random sample; do not infer a population relationship from this bounded subset.";
        return new AnalysisResult(plan, List.of("dimension", "value"), rows, explanation);
    }
    private List<Map<String,Object>> execute(QueryBuilder.Query query) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(query.sql())) {
            statement.setQueryTimeout(20);
            for (int i = 0; i < query.parameters().size(); i++) statement.setObject(i + 1, query.parameters().get(i));
            try (ResultSet rs = statement.executeQuery()) {
                List<Map<String,Object>> rows = new ArrayList<>();
                while (rs.next()) {
                    Map<String,Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                        Object value = rs.getObject(i);
                        if (value instanceof Number n && !Double.isFinite(n.doubleValue())) value = null;
                        if (value instanceof java.sql.Date || value instanceof java.time.temporal.TemporalAccessor) value = value.toString();
                        row.put(rs.getMetaData().getColumnLabel(i), value);
                    }
                    rows.add(row);
                }
                return rows;
            }
        }
    }
    @Override public synchronized void close() throws SQLException { connection.close(); }
}
