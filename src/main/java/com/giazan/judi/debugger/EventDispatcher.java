package com.giazan.judi.debugger;

import com.giazan.judi.model.BreakpointInfo;
import com.giazan.judi.session.DebuggerSession;
import com.sun.jdi.*;
import com.sun.jdi.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;

/**
 * Background daemon thread that pumps the JDI event queue for a single session.
 *
 * <p>Design notes:
 * <ul>
 *   <li>We do NOT call {@code EventSet.resume()} automatically for most events.
 *       The VM stays suspended until the user explicitly calls {@code resume} or
 *       a step tool.
 *   <li>For {@code ClassPrepareEvent} we DO resume so class loading can complete.
 *   <li>Breakpoint/Step events complete the pending future but keep the VM suspended.
 * </ul>
 */
public class EventDispatcher implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(EventDispatcher.class);
    private static final long POLL_TIMEOUT_MS = 500;

    private final DebuggerSession session;
    private final JdiDebugger debugger;
    private volatile boolean running = true;

    public EventDispatcher(DebuggerSession session, JdiDebugger debugger) {
        this.session = session;
        this.debugger = debugger;
    }

    public void stop() {
        running = false;
    }

    @Override
    public void run() {
        log.info("EventDispatcher started for session {}", session.sessionId);
        try {
            while (running) {
                EventQueue queue = session.vm.eventQueue();
                EventSet events = queue.remove(POLL_TIMEOUT_MS);
                if (events == null) continue;

                boolean shouldResume = false;
                for (Event event : events) {
                    shouldResume |= handleEvent(event);
                }
                if (shouldResume) {
                    events.resume();
                }
                // If shouldResume is false, the VM remains suspended.
            }
        } catch (VMDisconnectedException | InterruptedException e) {
            log.info("EventDispatcher exiting for session {}: {}", session.sessionId, e.getMessage());
        } catch (Exception e) {
            log.error("EventDispatcher error for session {}", session.sessionId, e);
        } finally {
            running = false;
        }
    }

    /**
     * Handles a single event.
     * @return true if the EventSet should be resumed after handling all events in it
     */
    private boolean handleEvent(Event event) {
        log.debug("Event for session {}: {}", session.sessionId, event.getClass().getSimpleName());

        if (event instanceof VMStartEvent) {
            // VM started — leave suspended so user can set breakpoints
            log.info("VMStartEvent for session {} — VM remains suspended", session.sessionId);
            return false;

        } else if (event instanceof ClassPrepareEvent cpe) {
            handleClassPrepare(cpe);
            return true; // resume so class loading can complete

        } else if (event instanceof BreakpointEvent bpe) {
            handleBreakpoint(bpe);
            return false; // keep VM suspended

        } else if (event instanceof StepEvent se) {
            handleStep(se);
            return false; // keep VM suspended

        } else if (event instanceof VMDeathEvent || event instanceof VMDisconnectEvent) {
            log.info("VM terminated for session {}", session.sessionId);
            running = false;
            CompletableFuture<Event> pending = session.getPendingOperation().getAndSet(null);
            if (pending != null) {
                pending.completeExceptionally(new VMDisconnectedException());
            }
            return false;
        }

        // Unknown event — resume by default
        return true;
    }

    private void handleClassPrepare(ClassPrepareEvent event) {
        ReferenceType refType = event.referenceType();
        log.debug("ClassPrepareEvent: {}", refType.name());

        // Resolve any deferred breakpoints for this class
        session.vm.eventRequestManager().classPrepareRequests().stream()
                .filter(r -> r.getProperty("breakpointId") != null)
                .forEach(r -> {
                    String bpId = (String) r.getProperty("breakpointId");
                    int lineNumber = (int) r.getProperty("lineNumber");
                    BreakpointInfo bp = session.getBreakpoints().get(bpId);
                    if (bp != null && !bp.resolved) {
                        boolean resolved = debugger.resolveBreakpoint(session, refType, lineNumber, bpId);
                        if (resolved) {
                            bp.resolved = true;
                            r.disable();
                            session.vm.eventRequestManager().deleteEventRequest(r);
                        }
                    }
                });
    }

    private void handleBreakpoint(BreakpointEvent event) {
        log.info("Breakpoint hit at {}:{} thread {}",
                event.location().declaringType().name(),
                event.location().lineNumber(),
                event.thread().name());

        CompletableFuture<Event> pending = session.getPendingOperation().getAndSet(null);
        if (pending != null) {
            pending.complete(event);
        }
        // VM stays suspended (we return false)
    }

    private void handleStep(StepEvent event) {
        log.info("Step completed at {}:{} thread {}",
                event.location().declaringType().name(),
                event.location().lineNumber(),
                event.thread().name());

        // Delete the one-shot step request
        event.virtualMachine().eventRequestManager().deleteEventRequest(event.request());

        CompletableFuture<Event> pending = session.getPendingOperation().getAndSet(null);
        if (pending != null) {
            pending.complete(event);
        }
        // VM stays suspended (we return false)
    }
}
