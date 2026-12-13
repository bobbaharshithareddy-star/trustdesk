package com.trustdesk.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.util.List;
import java.util.Map;

/** JSON helper for columns stored as text (portable across H2 and PostgreSQL). Uses snake_case like the API. */
public final class Json {

    public static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    private Json() {
    }

    public static String write(Object value) {
        try {
            return value == null ? null : MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON serialisation failed", e);
        }
    }

    public static List<String> stringList(String json) {
        return read(json, new TypeReference<List<String>>() {}, List.of());
    }

    public static Map<String, Object> map(String json) {
        return read(json, new TypeReference<Map<String, Object>>() {}, Map.of());
    }

    public static List<Map<String, Object>> mapList(String json) {
        return read(json, new TypeReference<List<Map<String, Object>>>() {}, List.of());
    }

    public static Object tree(String json) {
        return read(json, new TypeReference<Object>() {}, null);
    }

    public static <T> T read(String json, TypeReference<T> type, T fallback) {
        if (json == null || json.isBlank()) return fallback;
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON parse failed", e);
        }
    }
}
