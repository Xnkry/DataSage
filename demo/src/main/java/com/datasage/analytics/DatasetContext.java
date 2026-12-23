package com.datasage.analytics;

import com.datasage.model.*;
import java.sql.SQLException;
import java.util.*;

/** Owned by one imported dataset; accessed on the workspace's serial analytics executor. */
public final class DatasetContext {
    private final DuckDBEngine engine;
    private List<Map<String,Object>> profile;
    private Map<String,Object> quality;
    private final LinkedHashMap<String,AnalysisResult> results = new LinkedHashMap<>();
    private final List<Map<String,Object>> cleaningLog = new ArrayList<>();
    private final List<Map<String,String>> history = new ArrayList<>();
    private final Set<String> operationIds = new HashSet<>();
    private int revision;

    public DatasetContext(DuckDBEngine engine) throws SQLException {
        this.engine = engine; refresh();
        for (var column : profile) {
            cleaningLog.add(Map.of("action", "TRIM_WHITESPACE", "column", column.get("column"),
                "affected_records", column.get("trimmed_records"), "status", "APPLIED_TO_WORKING_COPY"));
            cleaningLog.add(Map.of("action", "PARSE_MISSING_TOKENS", "column", column.get("column"),
                "empty_strings", column.get("empty_strings"), "missing_tokens", column.get("missing_tokens"),
                "status", "APPLIED_TO_WORKING_COPY", "rule", "Blank, NULL, NA and N/A are treated as missing; original text retained."));
        }
    }
    public String id() { return engine.id(); }
    public DuckDBEngine engine() { return engine; }
    public List<Map<String,Object>> profile() { return profile; }
    public Map<String,Object> quality() { return quality; }
    public Map<String,AnalysisResult> results() { return Collections.unmodifiableMap(results); }
    public List<Map<String,Object>> cleaningLog() { return List.copyOf(cleaningLog); }
    public List<Map<String,String>> history() { return List.copyOf(history); }
    public void remember(String role, String message) {
        history.add(Map.of("role", role, "message", message));
        while (history.size() > 12) history.removeFirst();
    }
    public void addResult(String id, AnalysisResult result) {
        results.put(id, result);
        while (results.size()>36) results.remove(results.keySet().iterator().next());
    }
    public void claimOperation(String id) {
        if (!id.matches("[A-Za-z][A-Za-z0-9_-]{0,63}") || results.containsKey(id) || !operationIds.add(id))
            throw new IllegalArgumentException("Operation IDs must be unique within this dataset.");
    }
    public void refresh() throws SQLException { profile = engine.profile(); quality = engine.quality(); }
    public void seedOverview() throws SQLException {
        int i = 0;
        for (var result : new DashboardPlanner().create(engine)) results.put("overview_"+revision+"_"+i++, result);
    }
    public void resolveDuplicates(String operationId, boolean approved) throws SQLException {
        claimOperation(operationId);
        Map<String,Object> entry = new LinkedHashMap<>();
        entry.put("operation_id", operationId); entry.put("approved", approved); entry.put("before_quality", quality);
        if (approved) {
            entry.putAll(engine.removeDuplicates()); results.clear(); revision++; refresh(); seedOverview();
            entry.put("after_quality", quality);
        } else { entry.put("action", "DROP_DUPLICATES"); entry.put("status", "DECLINED"); }
        cleaningLog.add(entry);
    }
    public void clearConversation() { history.clear(); }
}
