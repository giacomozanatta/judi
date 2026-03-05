package com.giazan.judi.tools;

import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class SuspendHandler implements ToolHandler {
    @Override public String getName() { return "suspend"; }

    @Override public String getDescription() {
        return "Suspends all threads in the target JVM.";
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
        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }
        try {
            session.vm.suspend();
            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.put("status", "suspended");
            return JsonUtil.success(data);
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}
