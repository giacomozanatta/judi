package com.giazan.judi.server;

import com.giazan.judi.tools.*;
import com.giazan.judi.util.ErrorCodes;
import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ToolDispatcher {
    private static final Logger log = LoggerFactory.getLogger(ToolDispatcher.class);

    private final Map<String, ToolHandler> handlers = new LinkedHashMap<>();

    public ToolDispatcher() {
        register(new SpawnJvmHandler());
        register(new AttachJvmHandler());
        register(new TerminateJvmHandler());
        register(new ListActiveJvmsHandler());
        register(new ListThreadsHandler());
        register(new SetBreakpointHandler());
        register(new RemoveBreakpointHandler());
        register(new GetStackTraceHandler());
        register(new GetLocalsHandler());
        register(new SetLocalVariableHandler());
        register(new StepOverHandler());
        register(new StepIntoHandler());
        register(new ResumeHandler());
        register(new SuspendHandler());
    }

    private void register(ToolHandler handler) {
        handlers.put(handler.getName(), handler);
    }

    public ArrayNode listTools() {
        ArrayNode tools = JsonUtil.MAPPER.createArrayNode();
        for (ToolHandler h : handlers.values()) {
            ObjectNode tool = JsonUtil.MAPPER.createObjectNode();
            tool.put("name", h.getName());
            tool.put("description", h.getDescription());
            tool.set("inputSchema", h.getInputSchema());
            tools.add(tool);
        }
        return tools;
    }

    public ObjectNode dispatch(String toolName, JsonNode args) {
        ToolHandler handler = handlers.get(toolName);
        if (handler == null) {
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Unknown tool: " + toolName);
        }
        try {
            return handler.handle(args != null ? args : JsonUtil.MAPPER.createObjectNode());
        } catch (Exception e) {
            log.error("Error executing tool {}", toolName, e);
            return JsonUtil.error(ErrorCodes.TOOL_ERROR, "Tool error: " + e.getMessage());
        }
    }

    public int toolCount() {
        return handlers.size();
    }
}
