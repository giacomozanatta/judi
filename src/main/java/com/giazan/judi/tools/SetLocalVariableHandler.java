package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.model.LocalVariableInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class SetLocalVariableHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "set_local_variable"; }

    @Override public String getDescription() {
        return "Sets a local variable value in a specific stack frame of a suspended thread.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("threadId").put("type", "integer");
        props.putObject("frameIndex").put("type", "integer").put("description", "Stack frame index (0 = top)");
        props.putObject("variableName").put("type", "string");
        props.putObject("value").put("type", "string").put("description", "Raw value, parsed according to variable type");
        schema.putArray("required").add("sessionId").add("threadId").add("frameIndex").add("variableName").add("value");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        long threadId = JsonUtil.getLong(args, "threadId", -1);
        int frameIndex = JsonUtil.getInt(args, "frameIndex", 0);
        String variableName = JsonUtil.getString(args, "variableName");
        String value = JsonUtil.getString(args, "value");

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        if (variableName == null || variableName.isBlank()) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "variableName is required");
        }

        try {
            LocalVariableInfo updated = debugger.setLocalValue(session, threadId, frameIndex, variableName, value);
            if (updated == null) {
                return JsonUtil.error(ErrorCodes.THREAD_NOT_FOUND, "Thread not found: " + threadId);
            }
            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.put("frameIndex", frameIndex);
            data.put("threadId", threadId);
            data.set("variable", JsonUtil.MAPPER.valueToTree(updated));
            return JsonUtil.success(data);
        } catch (NumberFormatException e) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Invalid value format for target variable type: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, e.getMessage());
        } catch (com.sun.jdi.IncompatibleThreadStateException e) {
            return JsonUtil.error(ErrorCodes.INCOMPATIBLE_STATE, "Thread is not suspended");
        } catch (com.sun.jdi.AbsentInformationException e) {
            return JsonUtil.error(ErrorCodes.ABSENT_INFO,
                    "Debug info not available — compile with -g flag");
        } catch (com.sun.jdi.InvalidTypeException | com.sun.jdi.ClassNotLoadedException e) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Type mismatch while assigning variable: " + e.getMessage());
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}