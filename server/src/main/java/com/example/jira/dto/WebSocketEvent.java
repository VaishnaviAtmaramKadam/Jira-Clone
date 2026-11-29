package com.example.jira.dto;

import java.util.UUID;

public class WebSocketEvent {
    private String eventId;
    private String eventType;
    private String projectId;
    private Object payload;
    private long timestamp;

    public WebSocketEvent() {
        this.eventId = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
    }

    public WebSocketEvent(String eventType, String projectId, Object payload) {
        this.eventId = UUID.randomUUID().toString();
        this.eventType = eventType;
        this.projectId = projectId;
        this.payload = payload;
        this.timestamp = System.currentTimeMillis();
    }

    public WebSocketEvent(String eventType, String projectId, Object payload, long timestamp) {
        this.eventId = UUID.randomUUID().toString();
        this.eventType = eventType;
        this.projectId = projectId;
        this.payload = payload;
        this.timestamp = timestamp;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public Object getPayload() {
        return payload;
    }

    public void setPayload(Object payload) {
        this.payload = payload;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
