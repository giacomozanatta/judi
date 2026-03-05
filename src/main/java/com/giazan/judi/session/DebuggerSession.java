package com.giazan.judi.session;

import com.giazan.judi.model.BreakpointInfo;
import com.sun.jdi.VirtualMachine;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public class DebuggerSession {
    public final String sessionId;
    public final VirtualMachine vm;
    public final Process process;          // may be null for attach_jvm sessions
    public final int debugPort;

    private volatile long lastAccessTime;

    // breakpoint tracking
    private final AtomicLong bpCounter = new AtomicLong(0);
    private final Map<String, BreakpointInfo> breakpoints = new ConcurrentHashMap<>();
    private final Map<String, String> breakpointIssues = new ConcurrentHashMap<>();

    // pending step/resume operation
    private final AtomicReference<CompletableFuture<com.sun.jdi.event.Event>> pendingOperation =
            new AtomicReference<>(null);

    public DebuggerSession(String sessionId, VirtualMachine vm, Process process, int debugPort) {
        this.sessionId = sessionId;
        this.vm = vm;
        this.process = process;
        this.debugPort = debugPort;
        this.lastAccessTime = System.currentTimeMillis();
    }

    public void touch() {
        lastAccessTime = System.currentTimeMillis();
    }

    public long getLastAccessTime() {
        return lastAccessTime;
    }

    public String nextBreakpointId() {
        return "bp-" + bpCounter.incrementAndGet();
    }

    public void addBreakpoint(BreakpointInfo bp) {
        breakpoints.put(bp.id, bp);
        breakpointIssues.remove(bp.id);
    }

    public BreakpointInfo removeBreakpoint(String id) {
        breakpointIssues.remove(id);
        return breakpoints.remove(id);
    }

    public Map<String, BreakpointInfo> getBreakpoints() {
        return breakpoints;
    }

    public void setBreakpointIssue(String breakpointId, String issue) {
        breakpointIssues.put(breakpointId, issue);
    }

    public String getBreakpointIssue(String breakpointId) {
        return breakpointIssues.get(breakpointId);
    }

    public AtomicReference<CompletableFuture<com.sun.jdi.event.Event>> getPendingOperation() {
        return pendingOperation;
    }

    public void setPendingOperation(CompletableFuture<com.sun.jdi.event.Event> future) {
        pendingOperation.set(future);
    }
}
