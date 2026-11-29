package com.example.jira.model;

import java.time.Instant;
import java.util.UUID;

public class TimeLog {

    public enum RemainingEstimateMode {
        AUTO,
        LEAVE,
        CUSTOM
    }

    private String id = UUID.randomUUID().toString();
    private String userId;
    private String userName;
    private int timeSpentMinutes;
    private String description;
    private String workDate; // ISO date string "YYYY-MM-DD"
    private Instant createdAt = Instant.now();
    private Integer estimateSequence;
    private RemainingEstimateMode remainingEstimateMode;
    private Integer customRemainingEstimateMinutes;

    public TimeLog() {
    }

    public TimeLog(String userId, String userName, int timeSpentMinutes, String description) {
        this.id = UUID.randomUUID().toString();
        this.userId = userId;
        this.userName = userName;
        this.timeSpentMinutes = timeSpentMinutes;
        this.description = description;
        this.createdAt = Instant.now();
    }

    public TimeLog(String userId, String userName, int timeSpentMinutes, String description, String workDate) {
        this.id = UUID.randomUUID().toString();
        this.userId = userId;
        this.userName = userName;
        this.timeSpentMinutes = timeSpentMinutes;
        this.description = description;
        this.workDate = workDate;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public int getTimeSpentMinutes() {
        return timeSpentMinutes;
    }

    public void setTimeSpentMinutes(int timeSpentMinutes) {
        this.timeSpentMinutes = timeSpentMinutes;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getWorkDate() {
        return workDate;
    }

    public void setWorkDate(String workDate) {
        this.workDate = workDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Integer getEstimateSequence() {
        return estimateSequence;
    }

    public void setEstimateSequence(Integer estimateSequence) {
        this.estimateSequence = estimateSequence;
    }

    public RemainingEstimateMode getRemainingEstimateMode() {
        return remainingEstimateMode;
    }

    public void setRemainingEstimateMode(RemainingEstimateMode remainingEstimateMode) {
        this.remainingEstimateMode = remainingEstimateMode;
    }

    public Integer getCustomRemainingEstimateMinutes() {
        return customRemainingEstimateMinutes;
    }

    public void setCustomRemainingEstimateMinutes(Integer customRemainingEstimateMinutes) {
        this.customRemainingEstimateMinutes = customRemainingEstimateMinutes;
    }
}
