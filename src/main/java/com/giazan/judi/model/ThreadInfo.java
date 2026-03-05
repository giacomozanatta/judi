package com.giazan.judi.model;

public class ThreadInfo {
    public long id;
    public String name;
    public String status;
    public boolean suspended;

    public ThreadInfo(long id, String name, String status, boolean suspended) {
        this.id = id;
        this.name = name;
        this.status = status;
        this.suspended = suspended;
    }
}
