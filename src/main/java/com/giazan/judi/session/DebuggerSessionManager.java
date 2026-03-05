package com.giazan.judi.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class DebuggerSessionManager {
    private static final Logger log = LoggerFactory.getLogger(DebuggerSessionManager.class);
    private static final long SESSION_TTL_MS = 5 * 60 * 1000L; // 5 minutes

    private static final DebuggerSessionManager INSTANCE = new DebuggerSessionManager();

    private final ConcurrentHashMap<String, DebuggerSession> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "session-cleaner");
        t.setDaemon(true);
        return t;
    });

    private DebuggerSessionManager() {
        cleaner.scheduleAtFixedRate(this::cleanup, 60, 60, TimeUnit.SECONDS);
    }

    public static DebuggerSessionManager getInstance() {
        return INSTANCE;
    }

    public String generateSessionId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public void register(DebuggerSession session) {
        sessions.put(session.sessionId, session);
        log.info("Registered session {}", session.sessionId);
    }

    public DebuggerSession get(String sessionId) {
        DebuggerSession session = sessions.get(sessionId);
        if (session != null) session.touch();
        return session;
    }

    public DebuggerSession remove(String sessionId) {
        return sessions.remove(sessionId);
    }

    public Collection<DebuggerSession> all() {
        return sessions.values();
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        List<String> toRemove = new ArrayList<>();
        for (DebuggerSession session : sessions.values()) {
            if (now - session.getLastAccessTime() > SESSION_TTL_MS) {
                toRemove.add(session.sessionId);
            }
        }
        for (String id : toRemove) {
            DebuggerSession session = sessions.remove(id);
            if (session != null) {
                log.info("Evicting stale session {}", id);
                destroySession(session);
            }
        }
    }

    public void destroySession(DebuggerSession session) {
        try {
            session.vm.dispose();
        } catch (Exception e) {
            log.debug("Error disposing VM for session {}: {}", session.sessionId, e.getMessage());
        }
        if (session.process != null) {
            try {
                session.process.destroyForcibly();
            } catch (Exception e) {
                log.debug("Error destroying process for session {}: {}", session.sessionId, e.getMessage());
            }
        }
    }
}
