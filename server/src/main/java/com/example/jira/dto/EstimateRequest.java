package com.example.jira.dto;

public class EstimateRequest {

    private Integer originalEstimateMinutes;
    private Integer remainingEstimateMinutes;

    public EstimateRequest() {
    }

    public EstimateRequest(Integer originalEstimateMinutes, Integer remainingEstimateMinutes) {
        this.originalEstimateMinutes = originalEstimateMinutes;
        this.remainingEstimateMinutes = remainingEstimateMinutes;
    }

    public Integer getOriginalEstimateMinutes() {
        return originalEstimateMinutes;
    }

    public void setOriginalEstimateMinutes(Integer originalEstimateMinutes) {
        this.originalEstimateMinutes = originalEstimateMinutes;
    }

    public Integer getRemainingEstimateMinutes() {
        return remainingEstimateMinutes;
    }

    public void setRemainingEstimateMinutes(Integer remainingEstimateMinutes) {
        this.remainingEstimateMinutes = remainingEstimateMinutes;
    }
}
