package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.model.BreakpointInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class RemoveBreakpointHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "remove_breakpoint"; }

    @Override public String getDescription() {
        return "Removes a previously set breakpoint by its ID.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("breakpointId").put("type", "string");
        schema.putArray("required").add("sessionId").add("breakpointId");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        String breakpointId = JsonUtil.getString(args, "breakpointId");

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        BreakpointInfo bp = session.removeBreakpoint(breakpointId);
        if (bp == null) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Breakpoint not found: " + breakpointId);
        }

        try {
            debugger.removeBreakpoint(session, breakpointId);
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }

        ObjectNode data = JsonUtil.MAPPER.createObjectNode();
        data.put("breakpointId", breakpointId);
        data.put("status", "removed");
        return JsonUtil.success(data);
    }
}
