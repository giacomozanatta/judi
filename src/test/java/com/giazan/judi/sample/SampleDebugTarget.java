package com.giazan.judi.sample;

/**
 * Simple program used to demonstrate MCP debugger capabilities.
 * Compile with -g flag to preserve debug info.
 *
 * Usage:
 *   javac -g -d target/classes src/test/java/com/example/mcpdebug/sample/SampleDebugTarget.java
 *   # Then use spawn_jvm with className=com.giazan.judi.sample.SampleDebugTarget
 */
public class SampleDebugTarget {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("SampleDebugTarget starting");
        int total = 0;
        for (int i = 1; i <= 5; i++) {
            int result = compute(i);        // line 17 — good breakpoint location
            total += result;
            System.out.println("compute(" + i + ") = " + result + ", total=" + total);
            Thread.sleep(200);
        }
        System.out.println("Done. Total = " + total);
    }

    /**
     * Computes a simple value. Set a breakpoint at line 28 to inspect 'value' and 'squared'.
     */
    static int compute(int value) {
        int squared = value * value;
        int result = squared + value;
        return result;
    }
}
