package com.datasage.model;

import java.util.List;
import java.util.Map;

public record AnalysisResult(AnalysisPlan plan, List<String> columns, List<Map<String, Object>> rows,
                             String explanation) {}
