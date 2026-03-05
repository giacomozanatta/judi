package com.giazan.judi.tools;

import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.StepEvent;
import com.sun.jdi.request.StepRequest;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class StepOverHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "step_over"; }

    @Override public String getDescription() {
        return "Executes one line (step over) in the specified thread and waits for the step to complete.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("threadId").put("type", "integer");
        schema.putArray("required").add("sessionId").add("threadId");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        return doStep(args, StepRequest.STEP_OVER);
    }

    ObjectNode doStep(JsonNode args, int stepDepth) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        long threadId = JsonUtil.getLong(args, "threadId", -1);

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        try {
            StepRequest req = debugger.createStepRequest(session, threadId, stepDepth);
            if (req == null) {
                return JsonUtil.error(ErrorCodes.THREAD_NOT_FOUND, "Thread not found: " + threadId);
            }

            CompletableFuture<Event> future = new CompletableFuture<>();
            session.setPendingOperation(future);
            req.enable();
            session.vm.resume();

            Event event = future.get(15, TimeUnit.SECONDS);
            StepEvent se = (StepEvent) event;

            ObjectNode data = JsonUtil.MAPPER.createObjectNode();
            data.put("stoppedAt", se.location().declaringType().name() + ":" + se.location().lineNumber());
            data.put("className", se.location().declaringType().name());
            data.put("lineNumber", se.location().lineNumber());
            data.put("threadId", se.thread().uniqueID());
            return JsonUtil.success(data);

        } catch (TimeoutException e) {
            session.setPendingOperation(null);
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Step timed out after 15 seconds");
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM disconnected during step");
        }
    }
}
