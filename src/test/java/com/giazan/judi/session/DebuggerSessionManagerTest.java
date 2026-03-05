package com.giazan.judi.session;

import com.sun.jdi.VirtualMachine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class DebuggerSessionManagerTest {

    @AfterEach
    void cleanupSessions() {
        DebuggerSessionManager manager = DebuggerSessionManager.getInstance();
        manager.all().stream().map(s -> s.sessionId).toList().forEach(manager::remove);
    }

    @Test
    void generateSessionId_returnsEightCharIds() {
        DebuggerSessionManager manager = DebuggerSessionManager.getInstance();

        String id1 = manager.generateSessionId();
        String id2 = manager.generateSessionId();

        assertEquals(8, id1.length());
        assertEquals(8, id2.length());
        assertNotEquals(id1, id2);
    }

    @Test
    void registerGetRemove_managesLifecycleAndTouchesSession() throws Exception {
        DebuggerSessionManager manager = DebuggerSessionManager.getInstance();
        DebuggerSession session = new DebuggerSession("s-touch", mockVm(new AtomicBoolean(false)), null, 5005);

        setLastAccessTime(session, 1L);
        manager.register(session);

        DebuggerSession fetched = manager.get("s-touch");
        assertNotNull(fetched);
        assertTrue(fetched.getLastAccessTime() > 1L);

        DebuggerSession removed = manager.remove("s-touch");
        assertNotNull(removed);
        assertNull(manager.get("s-touch"));
    }

    @Test
    void cleanup_evictsStaleSessionsAndDestroysResources() throws Exception {
        DebuggerSessionManager manager = DebuggerSessionManager.getInstance();

        AtomicBoolean staleDisposed = new AtomicBoolean(false);
        AtomicBoolean freshDisposed = new AtomicBoolean(false);
        StubProcess staleProcess = new StubProcess();

        DebuggerSession stale = new DebuggerSession("stale-1", mockVm(staleDisposed), staleProcess, 5005);
        DebuggerSession fresh = new DebuggerSession("fresh-1", mockVm(freshDisposed), null, 5006);

        long now = System.currentTimeMillis();
        setLastAccessTime(stale, now - (6 * 60 * 1000L));
        setLastAccessTime(fresh, now);

        manager.register(stale);
        manager.register(fresh);

        Method cleanup = DebuggerSessionManager.class.getDeclaredMethod("cleanup");
        cleanup.setAccessible(true);
        cleanup.invoke(manager);

        assertNull(manager.get("stale-1"));
        assertNotNull(manager.get("fresh-1"));
        assertTrue(staleDisposed.get());
        assertTrue(staleProcess.destroyForciblyCalled.get());
        assertFalse(freshDisposed.get());
    }

    private static void setLastAccessTime(DebuggerSession session, long time) throws Exception {
        Field field = DebuggerSession.class.getDeclaredField("lastAccessTime");
        field.setAccessible(true);
        field.setLong(session, time);
    }

    private static VirtualMachine mockVm(AtomicBoolean disposed) {
        InvocationHandler handler = (proxy, method, args) -> {
            if ("dispose".equals(method.getName())) {
                disposed.set(true);
                return null;
            }
            if ("toString".equals(method.getName())) {
                return "MockVirtualMachine";
            }
            Class<?> returnType = method.getReturnType();
            if (returnType.equals(boolean.class)) return false;
            if (returnType.equals(int.class)) return 0;
            if (returnType.equals(long.class)) return 0L;
            if (returnType.equals(float.class)) return 0f;
            if (returnType.equals(double.class)) return 0d;
            if (returnType.equals(short.class)) return (short) 0;
            if (returnType.equals(byte.class)) return (byte) 0;
            if (returnType.equals(char.class)) return (char) 0;
            return null;
        };

        return (VirtualMachine) Proxy.newProxyInstance(
                DebuggerSessionManagerTest.class.getClassLoader(),
                new Class<?>[]{VirtualMachine.class},
                handler
        );
    }

    static class StubProcess extends Process {
        final AtomicBoolean destroyForciblyCalled = new AtomicBoolean(false);

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() {
            return 0;
        }

        @Override
        public int exitValue() {
            return 0;
        }

        @Override
        public void destroy() {
            destroyForciblyCalled.set(true);
        }

        @Override
        public Process destroyForcibly() {
            destroyForciblyCalled.set(true);
            return this;
        }

        @Override
        public boolean isAlive() {
            return false;
        }
    }
}
