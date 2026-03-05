# Agent Integration Guide

This document shows how to connect AI-agent MCP clients to this debugger server.

## 1) Build the server

```bash
mvn clean package
```

## 2) Choose launch command

Preferred command:

```bash
./run.sh
```

Equivalent direct command:

```bash
java --add-modules jdk.jdi -jar target/judi-1.0-SNAPSHOT.jar
```

## 3) Configure your MCP client

Most MCP clients use a config shaped like:

```json
{
  "mcpServers": {
    "java-debugger": {
      "command": "/absolute/path/to/java-debugger-mcp/run.sh",
      "args": [],
      "env": {}
    }
  }
}
```

Notes:

- Use an absolute path for `command`.
- Keep transport as stdio (default in most clients).
- Exact config file location/format can vary by client version.

## 4) Recommended agent workflow

1. `spawn_jvm` (or `attach_jvm`)
2. `set_breakpoint`
3. `resume`
4. If stopped: `get_stack_trace`, `get_locals`, `step_over` / `step_into`
5. `terminate_jvm`

For a strict evidence-first debugging behavior (especially for prompts like "Why is this code not working?"), use the dedicated guide and system prompt in [provable-debug-agent.md](provable-debug-agent.md).

## 5) Interpret resume outcomes correctly

Treat these as runtime states, not all as errors:

- `BREAKPOINT_HIT`: expected stop point.
- `VM_EXITED`: target finished before hitting a breakpoint.
- `TIMEOUT`: no stop event observed within timeout.

## 6) Reliability and safety recommendations

- Always terminate sessions after use.
- Prefer explicit classpath and deterministic sample targets in CI.
- Keep long-running debug sessions bounded with TTL/timeouts.
- Do not send logs to stdout (MCP protocol channel).

## 7) Recommended default for coding agents

Adopt a "tool-first" policy:

- Prefer debugger observations to speculative reasoning.
- Require at least one concrete runtime observation before claiming root cause.
- Include stop location, thread, and key locals in the final diagnosis.
- Mark confidence as high/medium/low based on evidence completeness.
