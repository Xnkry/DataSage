package com.datasage.model;

import java.util.List;

/** Bounded local import; values are never sent to the LLM. */
public record Dataset(String name, List<ColumnMetadata> columns, List<List<String>> rows) {
    public Dataset {
        columns = List.copyOf(columns);
        rows = rows.stream().map(List::copyOf).toList();
    }
}
