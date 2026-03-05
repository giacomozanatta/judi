package com.giazan.judi.debugger;

import com.giazan.judi.model.LocalVariableInfo;
import com.giazan.judi.model.StackFrameInfo;
import com.giazan.judi.model.ThreadInfo;
import com.giazan.judi.session.DebuggerSession;
import com.sun.jdi.*;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.ClassPrepareRequest;
import com.sun.jdi.request.StepRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class JdiDebugger {
    private static final Logger log = LoggerFactory.getLogger(JdiDebugger.class);

    // ── Thread listing ────────────────────────────────────────────────────────

    public List<ThreadInfo> listThreads(DebuggerSession session) {
        List<ThreadInfo> result = new ArrayList<>();
        for (ThreadReference t : session.vm.allThreads()) {
            String status = threadStatusString(t.status());
            result.add(new ThreadInfo(t.uniqueID(), t.name(), status, t.isSuspended()));
        }
        return result;
    }

    // ── Breakpoints ───────────────────────────────────────────────────────────

    /**
     * Sets a breakpoint. If the class is not loaded yet, registers a ClassPrepareRequest
     * so the EventDispatcher can resolve it later.
     */
    public boolean setBreakpoint(DebuggerSession session, String className, int lineNumber,
                                 String breakpointId) {
        List<ReferenceType> classes = session.vm.classesByName(className);
        if (!classes.isEmpty()) {
            return resolveBreakpoint(session, classes.get(0), lineNumber, breakpointId);
        } else {
            // Deferred: wait for ClassPrepareEvent
            ClassPrepareRequest cpr = session.vm.eventRequestManager().createClassPrepareRequest();
            cpr.addClassFilter(className);
            cpr.putProperty("breakpointId", breakpointId);
            cpr.putProperty("lineNumber", lineNumber);
            cpr.enable();
            log.info("Deferred breakpoint {} for class {} line {}", breakpointId, className, lineNumber);
            return false; // not yet resolved
        }
    }

    public boolean resolveBreakpoint(DebuggerSession session, ReferenceType refType,
                                     int lineNumber, String breakpointId) {
        try {
            List<Location> locations = refType.locationsOfLine(lineNumber);
            if (locations.isEmpty()) {
                log.warn("No locations found for {}:{}", refType.name(), lineNumber);
                String availableLines = refType.allLineLocations().stream()
                        .map(Location::lineNumber)
                        .distinct()
                        .sorted()
                        .map(String::valueOf)
                        .collect(Collectors.joining(", "));
                if (availableLines.isEmpty()) {
                    session.setBreakpointIssue(breakpointId,
                            "No executable code found in class " + refType.name());
                } else {
                    session.setBreakpointIssue(breakpointId,
                            "No executable code at line " + lineNumber + " in " + refType.name()
                                    + ". Available executable lines: " + availableLines);
                }
                return false;
            }
            BreakpointRequest req = session.vm.eventRequestManager()
                    .createBreakpointRequest(locations.get(0));
            req.putProperty("breakpointId", breakpointId);
            req.setSuspendPolicy(BreakpointRequest.SUSPEND_ALL);
            req.enable();
            log.info("Resolved breakpoint {} at {}:{}", breakpointId, refType.name(), lineNumber);
            return true;
        } catch (AbsentInformationException e) {
            log.warn("Absent debug info for {}: {}", refType.name(), e.getMessage());
            session.setBreakpointIssue(breakpointId,
                    "Debug information not available for " + refType.name() + " (compile with -g)");
            return false;
        }
    }

    public void removeBreakpoint(DebuggerSession session, String breakpointId) {
        session.vm.eventRequestManager().breakpointRequests().stream()
                .filter(r -> breakpointId.equals(r.getProperty("breakpointId")))
                .forEach(r -> {
                    r.disable();
                    session.vm.eventRequestManager().deleteEventRequest(r);
                });
        // Also remove any pending ClassPrepareRequest for this bp
        session.vm.eventRequestManager().classPrepareRequests().stream()
                .filter(r -> breakpointId.equals(r.getProperty("breakpointId")))
                .forEach(r -> {
                    r.disable();
                    session.vm.eventRequestManager().deleteEventRequest(r);
                });
    }

    // ── Stack trace ───────────────────────────────────────────────────────────

    public List<StackFrameInfo> getStackTrace(DebuggerSession session, long threadId)
            throws IncompatibleThreadStateException {
        ThreadReference thread = findThread(session, threadId);
        if (thread == null) return null;

        List<StackFrameInfo> frames = new ArrayList<>();
        List<StackFrame> stackFrames = thread.frames();
        for (int i = 0; i < stackFrames.size(); i++) {
            StackFrame sf = stackFrames.get(i);
            Location loc = sf.location();
            String source = "<unknown>";
            try { source = loc.sourceName(); } catch (AbsentInformationException ignored) {}
            frames.add(new StackFrameInfo(i,
                    loc.declaringType().name(),
                    loc.method().name(),
                    loc.lineNumber(),
                    source));
        }
        return frames;
    }

    // ── Local variables ───────────────────────────────────────────────────────

    public List<LocalVariableInfo> getLocals(DebuggerSession session, long threadId, int frameIndex)
            throws IncompatibleThreadStateException, AbsentInformationException {
        ThreadReference thread = findThread(session, threadId);
        if (thread == null) return null;

        StackFrame frame = thread.frames().get(frameIndex);
        List<LocalVariableInfo> result = new ArrayList<>();

        try {
            for (LocalVariable lv : frame.visibleVariables()) {
                Value val = frame.getValue(lv);
                result.add(new LocalVariableInfo(lv.name(), lv.typeName(), valueToString(val)));
            }
        } catch (AbsentInformationException e) {
            throw e;
        }
        return result;
    }

    public LocalVariableInfo setLocalValue(DebuggerSession session,
                                           long threadId,
                                           int frameIndex,
                                           String variableName,
                                           String value)
            throws IncompatibleThreadStateException, AbsentInformationException,
            InvalidTypeException, ClassNotLoadedException {
        ThreadReference thread = findThread(session, threadId);
        if (thread == null) return null;

        StackFrame frame = thread.frames().get(frameIndex);
        LocalVariable local = frame.visibleVariables().stream()
                .filter(v -> v.name().equals(variableName))
                .findFirst()
                .orElse(null);

        if (local == null) {
            throw new IllegalArgumentException("Local variable not found in frame: " + variableName);
        }

        Value mirrored = mirrorValueForType(session.vm, local.type(), value);
        frame.setValue(local, mirrored);
        Value updated = frame.getValue(local);
        return new LocalVariableInfo(local.name(), local.typeName(), valueToString(updated));
    }

    // ── Stepping ─────────────────────────────────────────────────────────────

    public StepRequest createStepRequest(DebuggerSession session, long threadId, int stepDepth) {
        ThreadReference thread = findThread(session, threadId);
        if (thread == null) return null;

        // Delete any existing step requests for this thread
        session.vm.eventRequestManager().stepRequests().stream()
                .filter(r -> r.thread().equals(thread))
                .forEach(r -> session.vm.eventRequestManager().deleteEventRequest(r));

        StepRequest req = session.vm.eventRequestManager()
                .createStepRequest(thread, StepRequest.STEP_LINE, stepDepth);
        req.addCountFilter(1);
        req.setSuspendPolicy(StepRequest.SUSPEND_ALL);
        return req;
    }

    // ── Suspend / Resume ──────────────────────────────────────────────────────

    public void suspendVm(DebuggerSession session) {
        session.vm.suspend();
    }

    public void resumeVm(DebuggerSession session) {
        session.vm.resume();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    public ThreadReference findThread(DebuggerSession session, long threadId) {
        return session.vm.allThreads().stream()
                .filter(t -> t.uniqueID() == threadId)
                .findFirst()
                .orElse(null);
    }

    private String threadStatusString(int status) {
        return switch (status) {
            case ThreadReference.THREAD_STATUS_ZOMBIE -> "ZOMBIE";
            case ThreadReference.THREAD_STATUS_RUNNING -> "RUNNING";
            case ThreadReference.THREAD_STATUS_SLEEPING -> "SLEEPING";
            case ThreadReference.THREAD_STATUS_MONITOR -> "MONITOR";
            case ThreadReference.THREAD_STATUS_WAIT -> "WAIT";
            case ThreadReference.THREAD_STATUS_NOT_STARTED -> "NOT_STARTED";
            default -> "UNKNOWN";
        };
    }

    private String valueToString(Value val) {
        if (val == null) return "null";
        return val.toString();
    }

    private Value mirrorValueForType(VirtualMachine vm, Type type, String rawValue) {
        if (type instanceof BooleanType) return vm.mirrorOf(Boolean.parseBoolean(rawValue));
        if (type instanceof ByteType) return vm.mirrorOf(Byte.parseByte(rawValue));
        if (type instanceof ShortType) return vm.mirrorOf(Short.parseShort(rawValue));
        if (type instanceof IntegerType) return vm.mirrorOf(Integer.parseInt(rawValue));
        if (type instanceof LongType) return vm.mirrorOf(Long.parseLong(rawValue));
        if (type instanceof FloatType) return vm.mirrorOf(Float.parseFloat(rawValue));
        if (type instanceof DoubleType) return vm.mirrorOf(Double.parseDouble(rawValue));
        if (type instanceof CharType) {
            if (rawValue == null || rawValue.length() != 1) {
                throw new IllegalArgumentException("char value must be exactly one character");
            }
            return vm.mirrorOf(rawValue.charAt(0));
        }

        if (type instanceof ReferenceType referenceType) {
            String typeName = referenceType.name();
            if ("java.lang.String".equals(typeName)) {
                if ("null".equals(rawValue)) {
                    return null;
                }
                return vm.mirrorOf(rawValue);
            }
            if ("null".equals(rawValue)) {
                return null;
            }
            throw new IllegalArgumentException("Unsupported reference type for assignment: " + typeName + " (only java.lang.String or null supported)");
        }

        throw new IllegalArgumentException("Unsupported variable type: " + type.name());
    }
}
