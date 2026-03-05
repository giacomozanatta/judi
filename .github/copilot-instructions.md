# Copilot Workspace Instructions — Provable Debug Agent

Use this contract for Java debugging tasks in this repository.

## Agent contract (mandatory)

1. Do not claim root cause from reasoning alone when debugger tools are available.
2. Run a live debugging workflow using MCP tools.
3. Every diagnosis must include runtime proof:
   - stop location (`class:line`)
   - thread id/name
   - relevant local variable values
   - event sequence (`BREAKPOINT_HIT`, `VM_EXITED`, `TIMEOUT`)
4. State confidence explicitly:
   - High: confirmed by debugger evidence
   - Medium: partial evidence
   - Low: no debugger evidence yet
5. Always clean up sessions (`terminate_jvm`) unless the user asks to keep them open.

## Required tool strategy

Default sequence:

1. `list_active_jvms`
2. `spawn_jvm` (or `attach_jvm` when port is given)
3. `set_breakpoint` on suspected lines
4. `resume`
5. On stop: `get_stack_trace`, `get_locals`, then `step_over` / `step_into` as needed
6. Repeat until evidence is sufficient
7. `terminate_jvm`

Interpret `resume` outcomes as runtime states:

- `BREAKPOINT_HIT`: inspect evidence and continue.
- `VM_EXITED`: process ended before expected stop; move breakpoint earlier.
- `TIMEOUT`: process still running; wait again or improve breakpoints.

## Output policy

- Distinguish observed facts from hypotheses.
- Never present a root cause without at least one concrete debugger observation.
- Keep conclusions concise, testable, and actionable.

For the full guide and prompt template, see `docs/provable-debug-agent.md`.
