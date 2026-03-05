# Judi: Java MCP Debugger Server

Judi is a Java Model Context Protocol (MCP) server that exposes JVM debugging tools over JSON-RPC, so AI agents can perform runtime debugging with concrete evidence instead of guesswork.

## Repository description (for GitHub "About")

MCP server for JVM debugging: spawn/attach Java processes, set breakpoints, step execution, inspect threads/stack/locals, and manage debug sessions via JSON-RPC.

## Why this project

- Gives MCP-compatible agents direct access to JVM debugging primitives.
- Supports an evidence-first workflow for bug diagnosis.
- Provides stable session management with automatic cleanup.
- Uses plain stdio transport, making it easy to integrate with existing MCP clients.

## Features

- Spawn or attach to debuggable JVMs.
- Manage multiple debugger sessions.
- Set and remove breakpoints, including deferred breakpoints for classes not loaded yet.
- Control execution with `resume`, `suspend`, `step_over`, and `step_into`.
- Inspect threads, stack traces, and local variables.
- Modify local variables in suspended frames (`set_local_variable`, primitives + `String`).
- Return structured tool results with explicit success/error envelopes.

## Tool catalog

- `spawn_jvm`
- `attach_jvm`
- `terminate_jvm`
- `list_active_jvms`
- `set_breakpoint`
- `remove_breakpoint`
- `resume`
- `suspend`
- `step_over`
- `step_into`
- `list_threads`
- `get_stack_trace`
- `get_locals`
- `set_local_variable`

## Tech stack

- Java 17
- Maven
- JDI (`jdk.jdi`)
- Jackson
- SLF4J + Logback
- JUnit 5

## Requirements

- JDK 17+
- Maven 3.8+

## Quick start

### 1. Build

```bash
mvn clean package
```

### 2. Run

```bash
./run.sh
```

Equivalent direct command:

```bash
java --add-modules jdk.jdi -jar target/judi-1.0-SNAPSHOT.jar
```

### 3. Run tests

```bash
mvn test
```

## How agent integration works

Judi implements MCP tool discovery and invocation (`tools/list`, `tools/call`) over stdio. A typical debugging flow is:

1. `spawn_jvm` or `attach_jvm`
2. `set_breakpoint`
3. `resume`
4. On stop, inspect with `get_stack_trace` and `get_locals`
5. Continue via `step_over` or `step_into`
6. `terminate_jvm`

`resume` returns runtime states that should be handled explicitly:

- `BREAKPOINT_HIT`: execution stopped at a breakpoint.
- `VM_EXITED`: target process ended.
- `TIMEOUT`: no stop event within the wait window.

Full integration guide: [docs/agent-integration.md](docs/agent-integration.md)

Provable debugging contract: [docs/provable-debug-agent.md](docs/provable-debug-agent.md)

## Architecture overview

```text
stdin -> McpServer -> ToolDispatcher -> ToolHandler -> JdiDebugger / JvmLauncher
                                                     <-> DebuggerSession
                                                     <-> EventDispatcher
```

- `McpServer` parses JSON-RPC requests and dispatches work.
- `ToolDispatcher` routes tool calls to handler implementations.
- `JdiDebugger` wraps JDI operations (breakpoints, stepping, locals, stack, threads).
- `DebuggerSessionManager` tracks active sessions and applies idle TTL cleanup.
- `EventDispatcher` consumes JDI events and coordinates breakpoint/step completion.

## Project layout

- `src/main/java/com/giazan/judi`: server, debugger core, tools, and session management
- `src/test/java/com/giazan/judi`: unit tests and sample targets
- `docs/`: integration and debugging workflow docs
- `run.sh`: launcher for local MCP use

## Important operational notes

- Stdout is the MCP transport channel. Keep logs on stderr or file output.
- The server expects JDI module access at runtime (`--add-modules jdk.jdi`).
- For deterministic automation, always terminate sessions after debugging.