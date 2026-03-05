# Judi Java MCP Debugger Server

A Java-based MCP (Model Context Protocol) server (`judi`) that exposes debugger tools so AI agents can manage and inspect JVM debugging sessions.

## What it does

- Spawns or attaches to debuggable JVMs
- Manages sessions and active debug targets
- Controls execution (`resume`, `suspend`, `step_over`, `step_into`)
- Handles breakpoints (set/remove)
- Reads runtime state (threads, stack traces, locals)
- Can modify local variables in suspended frames (`set_local_variable`)
- Speaks JSON-RPC over `stdin`/`stdout` using `Content-Length` framing

## Tech stack

- Java 17
- Maven
- JDI (`jdk.jdi` module)
- Jackson (JSON handling)
- JUnit 5 (tests)

## Requirements

- JDK 17+
- Maven 3.8+

## Build

```bash
mvn clean package
```

## Run

Use the helper script:

```bash
./run.sh
```

Or run the shaded JAR directly:

```bash
java --add-modules jdk.jdi -jar target/judi-1.0-SNAPSHOT.jar
```

## Test

```bash
mvn test
```

## Using this with AI agents

Goal: let coding agents (Copilot/Claude-compatible MCP clients) call debugger tools while reasoning about runtime behavior.

Practical notes:

- This server already exposes `tools/list` + `tools/call`, so agents can discover and invoke debugger tools.
- `resume` should be treated as a state result, not only success/failure:
	- `BREAKPOINT_HIT` → inspect stack/locals and continue.
	- `VM_EXITED` → valid terminal state (program ended before hit).
	- `TIMEOUT` → valid running state (no stop yet).
- Keep server logs on file / stderr only (never stdout), because stdout is the MCP transport channel.

See [docs/agent-integration.md](docs/agent-integration.md) for example MCP client configuration and recommended agent workflow.

For evidence-based diagnosis behavior (tool-first, provable debugging), see [docs/provable-debug-agent.md](docs/provable-debug-agent.md).

## Shipping checklist

- Build and publish the shaded JAR (`mvn clean package`).
- Tag a version and release `target/judi-<version>.jar`.
- Ship a stable launcher (`run.sh`) and document required Java version.
- Keep tool output schemas backward compatible (or version them).
- Add integration tests for key debugger flows (`spawn -> breakpoint -> resume -> inspect -> terminate`).
- Add guardrails for production usage (timeouts, session TTL, process cleanup).

## Project layout

- `src/main/java/com/giazan/judi` → server, tools, debugger/session logic
- `src/test/java/com/giazan/judi` → internal unit tests and sample debug target
- `run.sh` → launch helper for the packaged server