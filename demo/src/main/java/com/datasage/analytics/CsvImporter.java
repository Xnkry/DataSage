package com.datasage.analytics;

import com.datasage.model.*;
import org.apache.commons.csv.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import static com.datasage.model.ColumnMetadata.Type.*;

public final class CsvImporter {
    public static final int MAX_ROWS = 100000, MAX_COLUMNS = 50;
    private static final long MAX_BYTES = 20 * 1024 * 1024;
    public Dataset read(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > MAX_BYTES)
            throw new IllegalArgumentException("Choose a CSV file up to 20 MB.");
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) { return read(reader, path.getFileName().toString()); }
    }
    public Dataset read(Reader source, String name) throws IOException {
        // A reader overload also allows bundled demo data and deterministic tests.
        try (CSVParser csv = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true).setTrim(false).setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW).get().parse(source)) {
            List<String> headers = new ArrayList<>(csv.getHeaderNames());
            if (headers.isEmpty() || headers.size() > MAX_COLUMNS) throw new IllegalArgumentException("CSV needs 1–50 named columns.");
            headers.set(0, headers.getFirst().replace("\uFEFF", ""));
            Set<String> unique = new HashSet<>();
            for (String header : headers) {
                if (header.isBlank() || header.length() > 100 || header.chars().anyMatch(Character::isISOControl)
                        || !unique.add(header.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Column names must be unique, nonempty, and at most 100 characters.");
            }
            List<List<String>> rows = new ArrayList<>();
            long characters = 0;
            for (CSVRecord record : csv) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Import cancelled.");
                if (rows.size() >= MAX_ROWS) throw new IllegalArgumentException("This demo supports up to 100,000 rows per dataset.");
                if (record.size() != headers.size()) throw new IllegalArgumentException("CSV row " + record.getRecordNumber() + " has the wrong number of cells.");
                List<String> row = new ArrayList<>();
                for (String value : record) {
                    if (value.length() > 4096) throw new IllegalArgumentException("A CSV cell exceeds the 4,096-character limit.");
                    characters += value.length();
                    if (characters > MAX_BYTES) throw new IllegalArgumentException("CSV content exceeds the import limit.");
                    row.add(value);
                }
                rows.add(row);
            }
            if (rows.isEmpty()) throw new IllegalArgumentException("The CSV has no data rows.");
            List<ColumnMetadata> columns = new ArrayList<>();
            for (int i = 0; i < headers.size(); i++) {
                boolean numeric = true, bool = true, date = true, present = false;
                for (List<String> row : rows) {
                    String value = row.get(i).strip(); if (missing(value)) continue; present = true;
                    numeric &= number(value); bool &= value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false");
                    try { LocalDate.parse(value); } catch (RuntimeException ex) { date = false; }
                }
                var type = !present ? TEXT : numeric ? NUMBER : bool ? BOOLEAN : date ? DATE : TEXT;
                String header = headers.get(i);
                String normalized = header.toLowerCase(Locale.ROOT);
                boolean sensitive = normalized.matches(".*(email|phone|address|password|secret|token|ssn|patient|passport|birth|identifier|(^|[ _])id($|[ _])).*")
                    || normalized.matches("(name|first[ _]?name|last[ _]?name|full[ _]?name|user[ _]?name|customer[ _]?name|employee[ _]?name|contact[ _]?name)");
                columns.add(new ColumnMetadata(header, type, sensitive));
            }
            return new Dataset(name, columns, rows);
        } catch (UncheckedIOException ex) { throw new IOException("Malformed CSV. Check quotes, delimiters and UTF-8 encoding."); }
    }
    public static boolean missing(String value) { return value.isBlank() || Set.of("null", "na", "n/a").contains(value.strip().toLowerCase(Locale.ROOT)); }
    private boolean number(String value) {
        if (!value.matches("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?") || value.matches("[+-]?0\\d+")) return false;
        try { return Double.isFinite(Double.parseDouble(value)); } catch (NumberFormatException ex) { return false; }
    }
}
