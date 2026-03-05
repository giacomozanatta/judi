package com.giazan.judi.tools;

import com.giazan.judi.debugger.EventDispatcher;
import com.giazan.judi.debugger.JdiDebugger;
import com.giazan.judi.debugger.JvmLauncher;
import com.giazan.judi.session.DebuggerSession;
import com.giazan.judi.session.DebuggerSessionManager;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.jdi.Bootstrap;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class SpawnJvmHandler implements ToolHandler {
    private final JvmLauncher launcher = new JvmLauncher();
    private final JdiDebugger debugger = new JdiDebugger();

    @Override public String getName() { return "spawn_jvm"; }

    @Override public String getDescription() {
        return "Spawns a JVM process with JDWP enabled, then attaches the debugger to it. Returns a sessionId for subsequent operations.";
    }

    @Override public ObjectNode getInputSchema() {
        ObjectNode schema = JsonUtil.MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("className").put("type", "string").put("description", "Fully-qualified main class name");
        props.putObject("classpath").put("type", "string").put("description", "Classpath (defaults to current JVM classpath)");
        ObjectNode jvmArgs = props.putObject("jvmArgs");
        jvmArgs.put("type", "array");
        jvmArgs.putObject("items").put("type", "string");
        jvmArgs.put("description", "Additional JVM arguments");
        schema.putArray("required").add("className");
        return schema;
    }

    @Override public ObjectNode handle(JsonNode args) throws Exception {
        String className = JsonUtil.getString(args, "className");
        if (className == null || className.isBlank()) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "className is required");
        }
        String classpath = JsonUtil.getString(args, "classpath");

        List<String> jvmArgs = new ArrayList<>();
        JsonNode jvmArgsNode = args.get("jvmArgs");
        if (jvmArgsNode != null && jvmArgsNode.isArray()) {
            jvmArgsNode.forEach(n -> jvmArgs.add(n.asText()));
        }

        JvmLauncher.LaunchResult launch;
        try {
            launch = launcher.launch(className, classpath, jvmArgs);
        } catch (Exception e) {
            return JsonUtil.error(ErrorCodes.SPAWN_FAILED, "Failed to spawn JVM: " + e.getMessage());
        }

        VirtualMachine vm;
        try {
            vm = attach(launch.port());
        } catch (Exception e) {
            launch.process().destroyForcibly();
            return JsonUtil.error(ErrorCodes.ATTACH_FAILED, "Failed to attach debugger: " + e.getMessage());
        }

        String sessionId = DebuggerSessionManager.getInstance().generateSessionId();
        DebuggerSession session = new DebuggerSession(sessionId, vm, launch.process(), launch.port());
        DebuggerSessionManager.getInstance().register(session);

        // Start event dispatcher
        Thread dispatcher = new Thread(new EventDispatcher(session, debugger),
                "event-dispatcher-" + sessionId);
        dispatcher.setDaemon(true);
        dispatcher.start();

        ObjectNode data = JsonUtil.MAPPER.createObjectNode();
        data.put("sessionId", sessionId);
        data.put("debugPort", launch.port());
        data.put("mainClass", className);
        data.put("status", "suspended");
        return JsonUtil.success(data);
    }

    static VirtualMachine attach(int port) throws Exception {
        AttachingConnector connector = Bootstrap.virtualMachineManager()
                .attachingConnectors().stream()
                .filter(c -> c.name().equals("com.sun.jdi.SocketAttach"))
                .findFirst()
                .orElseThrow(() -> new Exception("SocketAttach connector not found"));

        Map<String, com.sun.jdi.connect.Connector.Argument> args = connector.defaultArguments();
        args.get("hostname").setValue("localhost");
        args.get("port").setValue(String.valueOf(port));
        return connector.attach(args);
    }
}
