package com.datasage.model;

import java.util.List;

/** No SQL or JavaScript can be supplied in this contract. Empty strings mean unused fields. */
public record AnalysisPlan(String intent, String title, String chartType, String groupBy,
                           String metric, String aggregation, String timeBucket,
                           List<Filter> filters, String direction, int limit) {
    public record Filter(String column, String operator, String value) {}
}
