package com.giazan.judi.server;

import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class McpServerTest {

    @Test
    void run_handlesInitializeToolsListAndToolsCallError() throws Exception {
        ToolDispatcher dispatcher = new ToolDispatcher();

        String init = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}";
        String toolsList = "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}";
        String toolsCallMissingParams = "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\"}";
        String notification = "{\"jsonrpc\":\"2.0\",\"method\":\"initialized\"}";

        ByteArrayInputStream in = new ByteArrayInputStream((
                frame(init) + frame(toolsList) + frame(toolsCallMissingParams) + frame(notification)
        ).getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        McpServer server = new McpServer(dispatcher, in, out);
        server.run();

        List<JsonNode> responses = parseFramedResponses(out.toByteArray());
        assertEquals(3, responses.size());

        JsonNode initResponse = byId(responses, 1);
        assertNotNull(initResponse);
        assertEquals("2.0", initResponse.get("jsonrpc").asText());
        assertEquals("2024-11-05", initResponse.get("result").get("protocolVersion").asText());

        JsonNode listResponse = byId(responses, 2);
        assertNotNull(listResponse);
        assertEquals(dispatcher.toolCount(), listResponse.get("result").get("tools").size());

        JsonNode toolCallResponse = byId(responses, 3);
        assertNotNull(toolCallResponse);
        assertEquals("params required for tools/call", toolCallResponse.get("result").get("error").asText());
    }

    @Test
    void run_returnsJsonRpcErrorForMissingMethod() throws Exception {
        ToolDispatcher dispatcher = new ToolDispatcher();

        String invalid = "{\"jsonrpc\":\"2.0\",\"id\":9}";
        ByteArrayInputStream in = new ByteArrayInputStream(frame(invalid).getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        McpServer server = new McpServer(dispatcher, in, out);
        server.run();

        List<JsonNode> responses = parseFramedResponses(out.toByteArray());
        assertEquals(1, responses.size());

        JsonNode response = responses.get(0);
        assertEquals(9, response.get("id").asInt());
        assertEquals(-32600, response.get("error").get("code").asInt());
        assertTrue(response.get("error").get("message").asText().contains("missing method"));
    }

    private static JsonNode byId(List<JsonNode> responses, int id) {
        return responses.stream()
                .filter(r -> r.has("id") && r.get("id").asInt() == id)
                .findFirst()
                .orElse(null);
    }

    private static String frame(String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        return "Content-Length: " + bytes.length + "\r\n\r\n" + json;
    }

    private static List<JsonNode> parseFramedResponses(byte[] payload) throws Exception {
        String raw = new String(payload, StandardCharsets.UTF_8);
        List<JsonNode> responses = new ArrayList<>();

        int idx = 0;
        while (idx < raw.length()) {
            int headerEnd = raw.indexOf("\r\n\r\n", idx);
            if (headerEnd < 0) break;

            String header = raw.substring(idx, headerEnd);
            String prefix = "Content-Length:";
            int p = header.indexOf(prefix);
            if (p < 0) break;

            int contentLength = Integer.parseInt(header.substring(p + prefix.length()).trim());
            int bodyStart = headerEnd + 4;
            int bodyEnd = bodyStart + contentLength;
            String body = raw.substring(bodyStart, bodyEnd);
            responses.add(JsonUtil.MAPPER.readTree(body));
            idx = bodyEnd;
        }

        return responses;
    }
}
