package com.giazan.judi.tools;

import com.giazan.judi.model.BreakpointInfo;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.Event;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class ResumeHandler implements ToolHandler {
    @Override public String getName() { return "resume"; }

    @Override public String getDescription() {
        return "Resumes the target JVM. Blocks until a breakpoint is hit or the VM exits (up to 60s timeout).";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("sessionId").put("type", "string");
        props.putObject("waitForEvent").put("type", "boolean")
                .put("description", "If true (default), block until next breakpoint/event");
        schema.putArray("required").add("sessionId");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String sessionId = JsonUtil.getString(args, "sessionId");
        JsonNode waitNode = args.get("waitForEvent");
        boolean waitForEvent = (waitNode == null || waitNode.asBoolean(true));

        DebuggerSession session = DebuggerSessionManager.getInstance().get(sessionId);
        if (session == null) {
            return JsonUtil.error(ErrorCodes.SESSION_NOT_FOUND, "Session not found: " + sessionId);
        }

        try {
            if (waitForEvent) {
                CompletableFuture<Event> future = new CompletableFuture<>();
                session.setPendingOperation(future);
                session.vm.resume();

                try {
                    Event event = future.get(60, TimeUnit.SECONDS);
                    ObjectNode data = JsonUtil.MAPPER.createObjectNode();
                    if (event instanceof BreakpointEvent bpe) {
                        data.put("event", "BREAKPOINT_HIT");
                        data.put("className", bpe.location().declaringType().name());
                        data.put("lineNumber", bpe.location().lineNumber());
                        data.put("threadId", bpe.thread().uniqueID());
                        data.put("threadName", bpe.thread().name());
                        String bpId = (String) bpe.request().getProperty("breakpointId");
                        if (bpId != null) data.put("breakpointId", bpId);
                    } else {
                        data.put("event", event.getClass().getSimpleName());
                    }
                    return JsonUtil.success(data);
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof com.sun.jdi.VMDisconnectedException) {
                        ObjectNode data = JsonUtil.MAPPER.createObjectNode();
                        data.put("event", "VM_EXITED");

                        var unresolved = session.getBreakpoints().values().stream()
                                .filter(bp -> !bp.resolved)
                                .toList();

                        if (!unresolved.isEmpty()) {
                            var unresolvedArray = JsonUtil.MAPPER.createArrayNode();
                            for (BreakpointInfo bp : unresolved) {
                                ObjectNode bpNode = unresolvedArray.addObject();
                                bpNode.put("breakpointId", bp.id);
                                bpNode.put("className", bp.className);
                                bpNode.put("lineNumber", bp.lineNumber);
                                String issue = session.getBreakpointIssue(bp.id);
                                if (issue != null) {
                                    bpNode.put("issue", issue);
                                }
                            }
                            data.set("unresolvedBreakpoints", unresolvedArray);
                            data.put("note", "Target VM exited before hitting unresolved breakpoints");
                        } else {
                            data.put("note", "Target VM exited before a breakpoint event was observed");
                        }

                        return JsonUtil.success(data);
                    }
                    return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Resume failed: " + e.getMessage());
                } catch (TimeoutException e) {
                    session.setPendingOperation(null);
                    ObjectNode data = JsonUtil.MAPPER.createObjectNode();
                    data.put("event", "TIMEOUT");
                    data.put("note", "No breakpoint hit within 60 seconds — VM continues running");
                    return JsonUtil.success(data);
                }
            } else {
                session.vm.resume();
                ObjectNode data = JsonUtil.MAPPER.createObjectNode();
                data.put("status", "resumed");
                return JsonUtil.success(data);
            }
        } catch (com.sun.jdi.VMDisconnectedException e) {
            return JsonUtil.error(ErrorCodes.VM_DISCONNECTED, "VM is disconnected");
        }
    }
}
