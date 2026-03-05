package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.model.StackFrameInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

public class GetStackTraceHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "get_stack_trace"; }

    @Override public String getDescription() {
        return "Returns the stack trace for a given thread in the target JVM.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("threadId").put("type", "integer").put("description", "Thread unique ID");
        schema.putArray("required").add("sessionId").add("threadId");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        long threadId = JsonUtil.getLong(args, "threadId", -1);

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        try {
            List<StackFrameInfo> frames = debugger.getStackTrace(session, threadId);
            if (frames == null) {
                return JsonUtil.error(ErrorCodes.THREAD_NOT_FOUND, "Thread not found: " + threadId);
            }
            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.set("frames", JsonUtil.MAPPER.valueToTree(frames));
            data.put("frameCount", frames.size());
            return JsonUtil.success(data);
        } catch (com.sun.jdi.IncompatibleThreadStateException e) {
            return JsonUtil.error(ErrorCodes.INCOMPATIBLE_STATE,
                    "Thread is not suspended — suspend it first");
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}
