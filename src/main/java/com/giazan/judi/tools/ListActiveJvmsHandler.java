package com.giazan.judi.tools;

import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class ListActiveJvmsHandler implements ToolHandler {
    @Override public String getName() { return "list_active_jvms"; }

    @Override public String getDescription() {
        return "Lists all active debug sessions.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        ArrayNode sessions = JsonUtil.MAPPER.createArrayNode();
        for (DebuggerSession session : DebuggerSessionManager.getInstance().all()) {
            ObjectNode s = JsonUtil.MAPPER.createObjectNode();
            s.put("sessionId", session.sessionId);
            s.put("debugPort", session.debugPort);
            s.put("hasProcess", session.process != null);
            s.put("breakpointCount", session.getBreakpoints().size());
            sessions.add(s);
        }
        ObjectNode data = JsonUtil.MAPPER.createObjectNode();
        data.set("sessions", sessions);
        data.put("count", sessions.size());
        return JsonUtil.success(data);
    }
}
