package com.example.jira.dto;

public class SprintTimeTrackingResponse {

    private final String sprintId;
    private final int totalLoggedMinutes;

    public SprintTimeTrackingResponse(String sprintId, int totalLoggedMinutes) {
        this.sprintId = sprintId;
        this.totalLoggedMinutes = totalLoggedMinutes;
    }

    public String getSprintId() {
        return sprintId;
    }

    public int getTotalLoggedMinutes() {
        return totalLoggedMinutes;
    }
}
