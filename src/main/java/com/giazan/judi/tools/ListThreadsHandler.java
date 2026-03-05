package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.model.ThreadInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

public class ListThreadsHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "list_threads"; }

    @Override public String getDescription() {
        return "Lists all threads in the target JVM.";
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
            List<ThreadInfo> threads = debugger.listThreads(session);
            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.set("threads", JsonUtil.MAPPER.valueToTree(threads));
            data.put("count", threads.size());
            return JsonUtil.success(data);
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}
