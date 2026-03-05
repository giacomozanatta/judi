package com.giazan.judi.debugger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JvmLauncher {
    private static final Logger log = LoggerFactory.getLogger(JvmLauncher.class);
    private static final Pattern PORT_PATTERN =
            Pattern.compile("Listening for transport dt_socket at address:\\s*(\\d+)");
    private static final int PORT_DETECT_TIMEOUT_SECONDS = 10;

    public record LaunchResult(Process process, int port) {}

    /**
     * Spawns a JVM with JDWP enabled on a random port (suspend=y).
     * Detects the assigned port by reading stderr.
     */
    public LaunchResult launch(String mainClass, String classpath, List<String> jvmArgs) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add(ProcessHandle.current().info().command().orElse("java"));
        cmd.add("-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:0");

        if (jvmArgs != null) {
            cmd.addAll(jvmArgs);
        }

        cmd.add("-cp");
        cmd.add(classpath != null ? classpath : System.getProperty("java.class.path"));
        cmd.add(mainClass);

        log.info("Launching JVM: {}", cmd);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(false);
        Process process = pb.start();

        // JDWP port can appear on either stdout or stderr depending on JVM version.
        // Java 25+ writes it to stdout; older JVMs write to stderr.
        CompletableFuture<Integer> portFuture = new CompletableFuture<>();

        Thread stderrReader = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.debug("JVM stderr: {}", line);
                    Matcher m = PORT_PATTERN.matcher(line);
                    if (m.find()) portFuture.complete(Integer.parseInt(m.group(1)));
                }
            } catch (Exception e) {
                if (!portFuture.isDone()) portFuture.completeExceptionally(e);
            }
        }, "jvm-stderr-reader");
        stderrReader.setDaemon(true);
        stderrReader.start();

        Thread stdoutReader = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.debug("JVM stdout: {}", line);
                    Matcher m = PORT_PATTERN.matcher(line);
                    if (m.find()) portFuture.complete(Integer.parseInt(m.group(1)));
                }
            } catch (Exception e) {
                if (!portFuture.isDone()) portFuture.completeExceptionally(e);
            }
        }, "jvm-stdout-reader");
        stdoutReader.setDaemon(true);
        stdoutReader.start();

        try {
            int port = portFuture.get(PORT_DETECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.info("JVM listening on JDWP port {}", port);
            return new LaunchResult(process, port);
        } catch (TimeoutException e) {
            process.destroyForcibly();
            throw new Exception("Timed out waiting for JVM to report JDWP port");
        }
    }
}
