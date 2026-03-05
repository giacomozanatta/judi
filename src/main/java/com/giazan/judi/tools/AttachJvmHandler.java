package com.giazan.judi.tools;

import com.giazan.judi.debugger.EventDispatcher;
import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.jdi.VirtualMachine;

public class AttachJvmHandler implements ToolHandler {
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "attach_jvm"; }

    @Override public String getDescription() {
        return "Attaches to an already-running JVM that has JDWP enabled on the given port.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("port").put("type", "integer").put("description", "JDWP port to attach to");
        props.putObject("host").put("type", "string").put("description", "Hostname (default: localhost)");
        schema.putArray("required").add("port");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        int port = JsonUtil.getInt(args, "port", -1);
        if (port < 0) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "port is required");
        }

        VirtualMachine vm;
        try {
            vm = SpawnJvmHandler.attach(port);
        } catch (Exception e) {
            return JsonUtil.error(ErrorCodes.ATTACH_FAILED, "Failed to attach: " + e.getMessage());
        }

        String sessionId = DebuggerSessionManager.getInstance().generateSessionId();
        DebuggerSession session = new DebuggerSession(sessionId, vm, null, port);
        DebuggerSessionManager.getInstance().register(session);

        Thread dispatcher = new Thread(new EventDispatcher(session, debugger),
                "event-dispatcher-" + sessionId);
        dispatcher.setDaemon(true);
        dispatcher.start();

        ObjectNode data = JsonUtil.MAPPER.createObjectNode();
        data.put("sessionId", sessionId);
        data.put("debugPort", port);
        data.put("status", "attached");
        return JsonUtil.success(data);
    }
}
