package com.giazan.judi.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class JsonUtil {
    public static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonUtil() {}

    public static ObjectNode success(Object data) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("success", true);
        root.set("data", MAPPER.valueToTree(data));
        return root;
    }

    public static ObjectNode error(String code, String message) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("success", false);
        ObjectNode err = root.putObject("error");
        err.put("code", code);
        err.put("message", message);
        return root;
    }

    public static String getString(JsonNode node, String field) {
        JsonNode f = node.get(field);
        return (f != null && !f.isNull()) ? f.asText() : null;
    }

    public static int getInt(JsonNode node, String field, int defaultValue) {
        JsonNode f = node.get(field);
        return (f != null && !f.isNull()) ? f.asInt() : defaultValue;
    }

    public static long getLong(JsonNode node, String field, long defaultValue) {
        JsonNode f = node.get(field);
        return (f != null && !f.isNull()) ? f.asLong() : defaultValue;
    }
}
