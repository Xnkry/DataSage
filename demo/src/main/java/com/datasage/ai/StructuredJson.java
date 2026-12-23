package com.datasage.ai;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.util.*;

/** Deliberately small strict JSON Schema subset. Unsupported keywords fail closed. */
public final class StructuredJson {
    private StructuredJson() {}
    static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private static final Set<String> TYPES = Set.of("object", "array", "string", "number", "integer", "boolean", "null");
    public static void validateSchema(JsonNode schema) {
        checkSchema(schema, 0);
        if (!schema.path("type").asText().equals("object")) invalidSchema();
    }
    private static void checkSchema(JsonNode schema, int depth) {
        if (schema == null || !schema.isObject() || depth > 16) invalidSchema();
        String type = schema.path("type").asText();
        if (!TYPES.contains(type)) invalidSchema();
        Set<String> allowed = new HashSet<>(Set.of("type", "description", "enum"));
        if (type.equals("object")) allowed.addAll(Set.of("properties", "required", "additionalProperties"));
        if (type.equals("array")) allowed.add("items");
        schema.fieldNames().forEachRemaining(key -> { if (!allowed.contains(key)) invalidSchema(); });
        if (schema.has("description") && !schema.get("description").isTextual()) invalidSchema();
        if (schema.has("enum") && (!schema.get("enum").isArray() || schema.get("enum").isEmpty())) invalidSchema();
        if (type.equals("object")) {
            JsonNode properties = schema.path("properties"), required = schema.path("required");
            if (!properties.isObject() || !required.isArray() || !schema.path("additionalProperties").isBoolean()
                    || schema.get("additionalProperties").asBoolean()) invalidSchema();
            Set<String> names = new HashSet<>();
            for (JsonNode field : required) {
                if (!field.isTextual() || !properties.has(field.asText()) || !names.add(field.asText())) invalidSchema();
            }
            if (names.size() != properties.size()) invalidSchema();
            properties.forEach(child -> checkSchema(child, depth + 1));
        }
        if (type.equals("array")) checkSchema(schema.get("items"), depth + 1);
        if (schema.has("enum")) {
            JsonNode withoutEnum = schema.deepCopy();
            ((com.fasterxml.jackson.databind.node.ObjectNode) withoutEnum).remove("enum");
            for (JsonNode choice : schema.get("enum")) {
                try { validateValue(choice, withoutEnum, depth); }
                catch (LLMException ex) { invalidSchema(); }
            }
        }
    }
    public static JsonNode parseAndValidate(String content, JsonNode schema) {
        validateSchema(schema);
        try {
            if (content == null || content.length() > 262144) invalidResponse();
            JsonNode value = MAPPER.readTree(content);
            validateValue(value, schema, 0);
            return value;
        } catch (java.io.IOException ex) {
            throw new LLMException(LLMException.Kind.INVALID_RESPONSE, "The model returned malformed JSON.");
        }
    }
    private static void validateValue(JsonNode value, JsonNode schema, int depth) {
        if (value == null || depth > 16) invalidResponse();
        boolean matches = switch (schema.path("type").asText()) {
            case "object" -> value.isObject(); case "array" -> value.isArray();
            case "string" -> value.isTextual(); case "number" -> value.isNumber();
            case "integer" -> value.isIntegralNumber(); case "boolean" -> value.isBoolean();
            case "null" -> value.isNull(); default -> false;
        };
        if (!matches) invalidResponse();
        if (schema.has("enum")) {
            boolean member = false;
            for (JsonNode choice : schema.get("enum")) if (choice.equals(value)) member = true;
            if (!member) invalidResponse();
        }
        if (value.isObject()) {
            JsonNode properties = schema.get("properties");
            if (value.size() != properties.size()) invalidResponse();
            properties.fields().forEachRemaining(entry -> validateValue(value.get(entry.getKey()), entry.getValue(), depth + 1));
        }
        if (value.isArray()) for (JsonNode item : value) validateValue(item, schema.get("items"), depth + 1);
    }
    private static void invalidSchema() {
        throw new LLMException(LLMException.Kind.INVALID_REQUEST, "Unsupported strict JSON schema. Use required properties, no extra fields, and supported types.");
    }
    private static void invalidResponse() {
        throw new LLMException(LLMException.Kind.INVALID_RESPONSE, "The model response does not match the requested JSON schema.");
    }
}
