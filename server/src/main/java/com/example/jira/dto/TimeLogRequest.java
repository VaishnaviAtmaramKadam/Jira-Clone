package com.example.jira.dto;

public class TimeLogRequest {

    private String userId;
    private String userName;
    private int timeSpentMinutes;
    private String description;
    private Integer remainingEstimateMinutes;
    private String remainingEstimateMode;
    private String workDate;

    public TimeLogRequest() {
    }

    public TimeLogRequest(String userId, String userName, int timeSpentMinutes, String description, Integer remainingEstimateMinutes) {
        this.userId = userId;
        this.userName = userName;
        this.timeSpentMinutes = timeSpentMinutes;
        this.description = description;
        this.remainingEstimateMinutes = remainingEstimateMinutes;
    }

    public TimeLogRequest(String userId, String userName, int timeSpentMinutes, String description, Integer remainingEstimateMinutes, String workDate) {
        this.userId = userId;
        this.userName = userName;
        this.timeSpentMinutes = timeSpentMinutes;
        this.description = description;
        this.remainingEstimateMinutes = remainingEstimateMinutes;
        this.workDate = workDate;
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

    public Integer getRemainingEstimateMinutes() {
        return remainingEstimateMinutes;
    }

    public void setRemainingEstimateMinutes(Integer remainingEstimateMinutes) {
        this.remainingEstimateMinutes = remainingEstimateMinutes;
    }

    public String getRemainingEstimateMode() {
        return remainingEstimateMode;
    }

    public void setRemainingEstimateMode(String remainingEstimateMode) {
        this.remainingEstimateMode = remainingEstimateMode;
    }

    public String getWorkDate() {
        return workDate;
    }

    public void setWorkDate(String workDate) {
        this.workDate = workDate;
    }
}
