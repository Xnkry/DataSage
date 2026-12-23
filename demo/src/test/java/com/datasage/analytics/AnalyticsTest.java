package com.datasage.analytics;

import com.datasage.model.*;
import com.datasage.visualization.ChartRenderer;
import java.io.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnalyticsTest {
    private Dataset csv(String text) throws Exception { return new CsvImporter().read(new StringReader(text), "test.csv"); }
    private AnalysisPlan plan(String chart, String group, String metric, String aggregation) {
        return new AnalysisPlan("chart", "Test", chart, group, metric, aggregation, "NONE", List.of(), "DESC", 30);
    }
    @Test void salesStatisticsAndAggregationUseActualRows() throws Exception {
        Dataset data = csv("region,revenue\nNorth,10\nSouth,30\nNorth,20\nSouth,\n");
        try (var engine = new DuckDBEngine(data)) {
            var stats = engine.profile().get(1);
            assertEquals(1L, stats.get("missing")); assertEquals(20.0, ((Number)stats.get("mean")).doubleValue());
            assertEquals(20.0, ((Number)stats.get("median")).doubleValue()); assertEquals(10.0, ((Number)stats.get("stddev")).doubleValue());
            var result = engine.analyze(plan("bar", "region", "revenue", "SUM"));
            assertEquals(2, result.rows().size());
            for (var row : result.rows()) assertEquals(30.0, ((Number)row.get("value")).doubleValue());
            assertNotNull(new ChartRenderer().options(result).get("series"));
        }
    }
    @Test void weatherDatesTimeSeriesAndCorrelation() throws Exception {
        Dataset data = csv("date,temperature,rain,storm\n2026-01-01,10,2,false\n2026-01-02,20,4,true\n2026-02-01,30,6,false\n");
        assertEquals(ColumnMetadata.Type.DATE, data.columns().getFirst().type());
        assertEquals(ColumnMetadata.Type.BOOLEAN, data.columns().get(3).type());
        try (var engine = new DuckDBEngine(data)) {
            var monthly = new AnalysisPlan("chart", "Monthly", "line", "date", "temperature", "AVG", "MONTH", List.of(), "ASC", 30);
            var rows = engine.analyze(monthly).rows(); assertEquals(2, rows.size());
            assertEquals("2026-01", rows.getFirst().get("dimension")); assertEquals(15.0, rows.getFirst().get("value"));
            assertEquals(1.0, ((Number)engine.analyze(plan("kpi", "temperature", "rain", "CORR")).rows().getFirst().get("value")).doubleValue(), 1e-12);
            assertEquals(3, engine.analyze(plan("scatter", "temperature", "rain", "NONE")).rows().size());
        }
    }
    @Test void healthcareMissingValuesAndTypedFilters() throws Exception {
        Dataset data = csv("patient_name,department,age,weight\nPrivate Person,Cardiology,40,80\nAnother Person,General,60,90\nThird Person,General,NA,\n");
        assertTrue(data.columns().getFirst().sensitive());
        try (var engine = new DuckDBEngine(data)) {
            var p = new AnalysisPlan("chart", "Filtered", "bar", "department", "*", "COUNT", "NONE",
                    List.of(new AnalysisPlan.Filter("age", "GE", "50")), "DESC", 10);
            var rows = engine.analyze(p).rows(); assertEquals(1, rows.size()); assertEquals(1L, rows.getFirst().get("value"));
            assertEquals(1L, engine.profile().get(2).get("missing"));
        }
    }
    @Test void injectionRemainsDataAndUnknownColumnsAreRejected() throws Exception {
        Dataset data = csv("category,value\n\"x' OR 1=1 --\",10\nordinary,20\n");
        var p = new AnalysisPlan("table", "Filtered", "table", "category", "value", "SUM", "NONE",
                List.of(new AnalysisPlan.Filter("category", "EQ", "x' OR 1=1 --")), "DESC", 10);
        var query = new QueryBuilder().build(data, p);
        assertFalse(query.sql().contains("OR 1=1")); assertEquals("x' OR 1=1 --", query.parameters().getFirst());
        try (var engine = new DuckDBEngine(data)) {
            assertEquals(10.0, engine.analyze(p).rows().getFirst().get("value"));
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(plan("bar", "users; DROP TABLE dataset", "value", "SUM")));
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(plan("kpi", "", "value", "read_csv")));
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(plan("bar", "category", "category", "SUM")));
            assertEquals(2, engine.profile().size());
        }
    }
    @Test void malformedAndEmptyImportsFailClearly() {
        for (String text : List.of("", "a,b\n", "a,a\n1,2\n", "a,b\n1,2,3\n", "a,b\n\"unfinished,2"))
            assertThrows(Exception.class, () -> csv(text));
    }
    @Test void quotedFieldsBomAndNumericIdentifierAreHandled() throws Exception {
        Dataset data = csv("\uFEFFcode,note,value\n001,\"hello, world\",2\n002,\"line one\nline two\",3\n");
        assertEquals("code", data.columns().getFirst().name());
        assertEquals(ColumnMetadata.Type.TEXT, data.columns().getFirst().type());
        assertEquals("hello, world", data.rows().getFirst().get(1));
        assertEquals(2, data.rows().size());
    }
    @Test void createsSeveralDifferentViewsWhenSchemaSupportsThem() throws Exception {
        var data = csv("date,region,units,revenue\n2026-01-01,North,2,20\n2026-02-01,South,4,40\n2026-03-01,North,3,30\n");
        try (var engine = new DuckDBEngine(data)) {
            var results = new DashboardPlanner().create(engine);
            assertEquals(List.of("bar", "doughnut", "line", "scatter", "bar", "bar"), results.stream().map(r -> r.plan().chartType()).toList());
        }
    }
    @Test void narrowImportsProvideOnlyJustifiedRenderableViews() throws Exception {
        for (String input : List.of("value\n1\n2\n", "flag\ntrue\nfalse\n", "email\nprivate@example.org\n",
                "day\n2026-01-01\n", "empty\nNULL\n", "kind\na\nb\n", "a,b\n1,\n,2\n")) {
            try (var engine = new DuckDBEngine(csv(input))) {
                var results = new DashboardPlanner().create(engine);
                assertFalse(results.isEmpty());
                for (var result : results) {
                    assertFalse(result.rows().isEmpty());
                    assertFalse(new ChartRenderer().options(result).toString().contains("private@example.org"));
                }
            }
        }
    }
    @Test void negativePieAndInvalidFiltersFailRatherThanMislead() throws Exception {
        Dataset data = csv("category,value\na,-2\nb,4\n");
        try (var engine = new DuckDBEngine(data)) {
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(plan("pie", "category", "value", "SUM")));
            var p = new AnalysisPlan("chart", "bad", "bar", "category", "value", "SUM", "NONE",
                    List.of(new AnalysisPlan.Filter("value", "GE", "not-a-number")), "DESC", 30);
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(p));
        }
    }
}
