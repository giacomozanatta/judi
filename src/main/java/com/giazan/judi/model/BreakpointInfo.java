package com.giazan.judi.model;

public class BreakpointInfo {
    public String id;
    public String className;
    public int lineNumber;
    public boolean resolved;

    public BreakpointInfo(String id, String className, int lineNumber, boolean resolved) {
        this.id = id;
        this.className = className;
        this.lineNumber = lineNumber;
        this.resolved = resolved;
    }
}
