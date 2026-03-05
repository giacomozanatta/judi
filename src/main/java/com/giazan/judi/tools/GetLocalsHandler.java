package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.model.LocalVariableInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

public class GetLocalsHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "get_locals"; }

    @Override public String getDescription() {
        return "Returns local variables for a specific stack frame of a suspended thread.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("threadId").put("type", "integer");
        props.putObject("frameIndex").put("type", "integer").put("description", "Stack frame index (0 = top)");
        schema.putArray("required").add("sessionId").add("threadId").add("frameIndex");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        long threadId = JsonUtil.getLong(args, "threadId", -1);
        int frameIndex = JsonUtil.getInt(args, "frameIndex", 0);

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        try {
            List<LocalVariableInfo> locals = debugger.getLocals(session, threadId, frameIndex);
            if (locals == null) {
                return JsonUtil.error(ErrorCodes.THREAD_NOT_FOUND, "Thread not found: " + threadId);
            }
            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.set("locals", JsonUtil.MAPPER.valueToTree(locals));
            data.put("frameIndex", frameIndex);
            return JsonUtil.success(data);
        } catch (com.sun.jdi.IncompatibleThreadStateException e) {
            return JsonUtil.error(ErrorCodes.INCOMPATIBLE_STATE, "Thread is not suspended");
        } catch (com.sun.jdi.AbsentInformationException e) {
            return JsonUtil.error(ErrorCodes.ABSENT_INFO,
                    "Debug info not available — compile with -g flag");
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}
