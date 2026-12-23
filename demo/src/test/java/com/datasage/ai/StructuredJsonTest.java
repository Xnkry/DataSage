package com.datasage.ai;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StructuredJsonTest {
    private JsonNode schema() throws Exception {
        return StructuredJson.MAPPER.readTree(getClass().getResourceAsStream("connectivity-schema.json"));
    }
    @Test void rejectsExtraMissingWrongTypesAndDuplicateFields() throws Exception {
        JsonNode schema = schema();
        String[] invalid = {"{}", "[]", "null", "", "{} {}",
                "{\"status\":\"ok\",\"status\":\"ok\",\"provider\":\"groq\",\"message\":\"ready\",\"execution\":\"local_duckdb\"}",
                "{\"status\":\"wrong\",\"provider\":\"groq\",\"message\":\"ready\",\"execution\":\"local_duckdb\"}",
                "{\"status\":\"ok\",\"provider\":\"groq\",\"message\":2,\"execution\":\"local_duckdb\"}",
                "{\"status\":\"ok\",\"provider\":\"groq\",\"message\":\"ready\",\"execution\":\"local_duckdb\",\"sql\":\"SELECT 1\"}"};
        for (String content : invalid) assertThrows(LLMException.class, () -> StructuredJson.parseAndValidate(content, schema));
    }
    @Test void unsupportedSchemaKeywordsAndOptionalFieldsFailClosed() throws Exception {
        var schema = (com.fasterxml.jackson.databind.node.ObjectNode) schema();
        schema.put("$ref", "file:///private");
        assertThrows(LLMException.class, () -> StructuredJson.validateSchema(schema));
        schema.remove("$ref"); schema.putArray("required").add("status");
        assertThrows(LLMException.class, () -> StructuredJson.validateSchema(schema));
    }
    @Test void validatesNestedArraysAndPrimitiveTypes() throws Exception {
        var schema = StructuredJson.MAPPER.readTree("""
            {"type":"object","properties":{
              "values":{"type":"array","items":{"type":"integer"}},
              "ready":{"type":"boolean"}},
              "required":["values","ready"],"additionalProperties":false}
            """);
        assertTrue(StructuredJson.parseAndValidate("{\"values\":[1,2],\"ready\":true}", schema).get("ready").asBoolean());
        assertThrows(LLMException.class, () -> StructuredJson.parseAndValidate("{\"values\":[1.5],\"ready\":true}", schema));
    }
}
