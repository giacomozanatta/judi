package com.giazan.judi.server;

import com.giazan.judi.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * JSON-RPC 2.0 server over stdin/stdout using LSP Content-Length framing.
 *
 * <p>Wire format:
 * <pre>
 * Content-Length: &lt;N&gt;\r\n
 * \r\n
 * &lt;N bytes of UTF-8 JSON&gt;
 * </pre>
 */
public class McpServer {
    private static final Logger log = LoggerFactory.getLogger(McpServer.class);

    private enum TransportMode {
        UNKNOWN,
        FRAMED,
        LINE_DELIMITED
    }

    private final ToolDispatcher dispatcher;
    private final InputStream in;
    private final OutputStream out;
    private final ReentrantLock writeLock = new ReentrantLock();
    private volatile TransportMode transportMode = TransportMode.UNKNOWN;

    private static final String SERVER_NAME    = "judi";
    private static final String SERVER_VERSION = "1.0.0";

    public McpServer(ToolDispatcher dispatcher, InputStream in, OutputStream out) {
        this.dispatcher = dispatcher;
        this.in = in;
        this.out = out;
    }

    public void run() throws IOException {
        log.info("McpServer started — {} tools registered", dispatcher.toolCount());

        List<Thread> pending = new ArrayList<>();
        while (true) {
            String firstLine = readHeaderLine(in);
            if (firstLine == null) {
                log.info("No input available — assuming EOF");
                break;
            }

            String body;
            String trimmed = firstLine.trim();

            if (trimmed.startsWith("{")) {
                // Compatibility mode: some MCP clients send line-delimited JSON-RPC.
                transportMode = TransportMode.LINE_DELIMITED;
                body = firstLine;
                log.debug("Received (line-delimited): {}", body);
            } else {
                // Standard mode: LSP/MCP Content-Length framing.
                transportMode = TransportMode.FRAMED;
                int contentLength = -1;
                String line = firstLine;
                while (line != null) {
                    if (line.isEmpty()) break; // blank line separates headers from body
                    int separator = line.indexOf(':');
                    if (separator > 0) {
                        String name = line.substring(0, separator).trim();
                        String value = line.substring(separator + 1).trim();
                        if ("content-length".equalsIgnoreCase(name)) {
                            contentLength = Integer.parseInt(value);
                        }
                    }
                    line = readHeaderLine(in);
                }

                if (contentLength < 0) {
                    if (!trimmed.isEmpty()) {
                        log.warn("Unrecognized input frame (no Content-Length): {}", firstLine);
                        continue;
                    }
                    continue;
                }

                byte[] buf = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = in.read(buf, read, contentLength - read);
                    if (n < 0) break;
                    read += n;
                }
                body = new String(buf, 0, read, StandardCharsets.UTF_8);
                log.debug("Received: {}", body);
            }

            final String msgBody = body;
            // Handle each message in its own thread to support concurrent tool calls
            Thread t = Thread.ofVirtual().start(() -> {
                try {
                    handleMessage(msgBody);
                } catch (Exception e) {
                    log.error("Error handling message", e);
                }
            });
            pending.add(t);
        }
        // Wait for all in-flight message handlers to complete before exiting
        for (Thread t : pending) {
            try { t.join(10_000); } catch (InterruptedException ignored) {}
        }
        log.info("McpServer loop ended");
    }

    private String readHeaderLine(InputStream input) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        while (true) {
            int b = input.read();
            if (b == -1) {
                if (buffer.size() == 0) {
                    return null;
                }
                break;
            }
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                buffer.write(b);
            }
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private void handleMessage(String body) throws Exception {
        JsonNode msg = JsonUtil.MAPPER.readTree(body);
        JsonNode idNode = msg.get("id");
        String method = msg.has("method") ? msg.get("method").asText() : null;

        // Notifications (no id) — no response required
        boolean isNotification = (idNode == null || idNode.isNull());

        if (method == null) {
            if (!isNotification) {
                sendError(idNode, -32600, "Invalid Request: missing method");
            }
            return;
        }

        try {
            ObjectNode result = route(method, msg);
            if (!isNotification) {
                sendResult(idNode, result);
            }
        } catch (Exception e) {
            log.error("Error routing method {}", method, e);
            if (!isNotification) {
                sendError(idNode, -32603, "Internal error: " + e.getMessage());
            }
        }
    }

    private ObjectNode route(String method, JsonNode msg) {
        JsonNode params = msg.get("params");
        return switch (method) {
            case "initialize" -> handleInitialize(params);
            case "initialized" -> null; // notification, no response needed
            case "tools/list" -> handleToolsList();
            case "tools/call" -> handleToolsCall(params);
            case "ping" -> {
                ObjectNode pong = JsonUtil.MAPPER.createObjectNode();
                yield pong;
            }
            default -> {
                ObjectNode err = JsonUtil.MAPPER.createObjectNode();
                err.put("error", "Method not found: " + method);
                yield err;
            }
        };
    }

    private ObjectNode handleInitialize(JsonNode params) {
        ObjectNode result = JsonUtil.MAPPER.createObjectNode();
        result.put("protocolVersion", "2024-11-05");
        ObjectNode info = result.putObject("serverInfo");
        info.put("name", SERVER_NAME);
        info.put("version", SERVER_VERSION);
        ObjectNode capabilities = result.putObject("capabilities");
        capabilities.putObject("tools");
        return result;
    }

    private ObjectNode handleToolsList() {
        ArrayNode tools = dispatcher.listTools();
        ObjectNode result = JsonUtil.MAPPER.createObjectNode();
        result.set("tools", tools);
        return result;
    }

    private ObjectNode handleToolsCall(JsonNode params) {
        if (params == null) {
            return errorResult("params required for tools/call");
        }
        String toolName = params.has("name") ? params.get("name").asText() : null;
        if (toolName == null) {
            return errorResult("tool name required");
        }
        JsonNode args = params.get("arguments");
        ObjectNode toolResult = dispatcher.dispatch(toolName, args);

        // Wrap in MCP content format
        ObjectNode result = JsonUtil.MAPPER.createObjectNode();
        ArrayNode content = result.putArray("content");
        ObjectNode textContent = content.addObject();
        textContent.put("type", "text");
        try {
            textContent.put("text", JsonUtil.MAPPER.writeValueAsString(toolResult));
        } catch (Exception e) {
            textContent.put("text", "{\"success\":false,\"error\":{\"code\":\"SERIALIZATION_ERROR\"}}");
        }
        return result;
    }

    private ObjectNode errorResult(String message) {
        ObjectNode result = JsonUtil.MAPPER.createObjectNode();
        result.put("error", message);
        return result;
    }

    private void sendResult(JsonNode id, ObjectNode result) throws IOException {
        if (result == null) return;
        ObjectNode response = JsonUtil.MAPPER.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", id);
        response.set("result", result);
        writeMessage(response);
    }

    private void sendError(JsonNode id, int code, String message) throws IOException {
        ObjectNode response = JsonUtil.MAPPER.createObjectNode();
        response.put("jsonrpc", "2.0");
        if (id != null) response.set("id", id); else response.putNull("id");
        ObjectNode error = response.putObject("error");
        error.put("code", code);
        error.put("message", message);
        writeMessage(response);
    }

    private void writeMessage(ObjectNode response) throws IOException {
        byte[] bytes = JsonUtil.MAPPER.writeValueAsBytes(response);

        writeLock.lock();
        try {
            if (transportMode == TransportMode.LINE_DELIMITED) {
                out.write(bytes);
                out.write('\n');
            } else {
                String header = "Content-Length: " + bytes.length + "\r\n\r\n";
                byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);
                out.write(headerBytes);
                out.write(bytes);
            }
            out.flush();
            log.debug("Sent {} bytes using {} transport", bytes.length, transportMode);
        } finally {
            writeLock.unlock();
        }
    }
}
