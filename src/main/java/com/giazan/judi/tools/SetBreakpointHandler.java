package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.model.BreakpointInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class SetBreakpointHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "set_breakpoint"; }

    @Override public String getDescription() {
        return "Sets a breakpoint at a specific class and line number. Supports deferred breakpoints for not-yet-loaded classes.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("className").put("type", "string").put("description", "Fully-qualified class name");
        props.putObject("lineNumber").put("type", "integer");
        schema.putArray("required").add("sessionId").add("className").add("lineNumber");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        String className = JsonUtil.getString(args, "className");
        int lineNumber = JsonUtil.getInt(args, "lineNumber", -1);

        if (className == null || lineNumber < 0) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "className and lineNumber are required");
        }

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        try {
            String bpId = session.nextBreakpointId();
            boolean resolved = debugger.setBreakpoint(session, className, lineNumber, bpId);
            BreakpointInfo bp = new BreakpointInfo(bpId, className, lineNumber, resolved);
            session.addBreakpoint(bp);

            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.put("breakpointId", bpId);
            data.put("className", className);
            data.put("lineNumber", lineNumber);
            data.put("resolved", resolved);
            if (!resolved) {
                data.put("note", "Breakpoint deferred — will activate when class is loaded");
            }
            return JsonUtil.success(data);
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}
