package com.giazan.judi.model;

public class StackFrameInfo {
    public int index;
    public String className;
    public String methodName;
    public int lineNumber;
    public String sourceName;

    public StackFrameInfo(int index, String className, String methodName, int lineNumber, String sourceName) {
        this.index = index;
        this.className = className;
        this.methodName = methodName;
        this.lineNumber = lineNumber;
        this.sourceName = sourceName;
    }
}
