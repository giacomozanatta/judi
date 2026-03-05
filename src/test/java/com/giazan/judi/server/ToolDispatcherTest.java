package com.giazan.judi.server;

import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ToolDispatcherTest {

    @Test
    void listTools_containsAllRegisteredToolsAndSchemas() {
        ToolDispatcher dispatcher = new ToolDispatcher();

        ArrayNode tools = dispatcher.listTools();

        assertEquals(dispatcher.toolCount(), tools.size());
        assertTrue(tools.size() > 0);

        tools.forEach(tool -> {
            assertTrue(tool.hasNonNull("name"));
            assertTrue(tool.hasNonNull("description"));
            assertTrue(tool.has("inputSchema"));
            assertEquals("object", tool.get("inputSchema").get("type").asText());
        });
    }

    @Test
    void dispatch_unknownTool_returnsToolError() {
        ToolDispatcher dispatcher = new ToolDispatcher();

        ObjectNode result = dispatcher.dispatch("does_not_exist", JsonUtil.MAPPER.createObjectNode());

        assertFalse(result.get("success").asBoolean());
        assertEquals(ErrorCodes.TOOL_ERROR, result.get("error").get("code").asText());
        assertTrue(result.get("error").get("message").asText().contains("Unknown tool"));
    }

    @Test
    void dispatch_nullArgs_passesEmptyObjectToHandler() {
        ToolDispatcher dispatcher = new ToolDispatcher();

        ObjectNode result = dispatcher.dispatch("list_active_jvms", null);

        assertTrue(result.get("success").asBoolean());
        assertTrue(result.get("data").has("sessions"));
        assertTrue(result.get("data").has("count"));
    }
}
