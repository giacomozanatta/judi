package com.giazan.judi.tools;

import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class TerminateJvmHandler implements ToolHandler {
    @Override public String getName() { return "terminate_jvm"; }

    @Override public String getDescription() {
        return "Terminates a debug session and its associated JVM process.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        schema.putArray("required").add("sessionId");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        DebuggerSession session = DebuggerSessionManager.getInstance().remove(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }
        DebuggerSessionManager.getInstance().destroySession(session);
        ObjectNode data = JsonUtil.MAPPER.createObjectNode();
        data.put("sessionId", sessionId);
        data.put("status", "terminated");
        return JsonUtil.success(data);
    }
}
