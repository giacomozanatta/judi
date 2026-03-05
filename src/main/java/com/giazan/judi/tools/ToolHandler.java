package com.giazan.judi.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public interface ToolHandler {
    String getName();
    String getDescription();
    /** JSON Schema object for the tool's input parameters */
    ObjectNode getInputSchema();
    ObjectNode handle(JsonNode args) throws Exception;
}
