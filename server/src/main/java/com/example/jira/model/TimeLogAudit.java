package com.example.jira.model;

import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "timelog_audits")
public class TimeLogAudit {
    @Id
    private ObjectId id;

    private String timeLogId;
    private String issueId;
    private String action; // CREATE, EDIT, DELETE
    private String userId;
    private String userName;
    private Instant timestamp;
    // previous values
    private Integer previousTimeSpentMinutes;
    private String previousDescription;
    private String previousWorkDate;
    private String previousRemainingEstimateMode;
    private Integer previousCustomRemainingEstimateMinutes;
    // new values
    private Integer newTimeSpentMinutes;
    private String newDescription;
    private String newWorkDate;
    private String newRemainingEstimateMode;
    private Integer newCustomRemainingEstimateMinutes;

    // Generic issue-field change audit details
    private String fieldName;
    private String previousValue;
    private String newValue;

    public TimeLogAudit() {}

    public TimeLogAudit(String issueId, String userId, String userName,
                        String fieldName, String previousValue, String newValue) {
        this.issueId = issueId;
        this.action = "ISSUE_UPDATE";
        this.userId = userId;
        this.userName = userName;
        this.fieldName = fieldName;
        this.previousValue = previousValue;
        this.newValue = newValue;
        this.timestamp = Instant.now();
    }

    public TimeLogAudit(String timeLogId, String issueId, String action, String userId, String userName,
                        Integer previousTimeSpentMinutes, String previousDescription, String previousWorkDate,
                        Integer newTimeSpentMinutes, String newDescription, String newWorkDate,
                        String previousRemainingEstimateMode, Integer previousCustomRemainingEstimateMinutes,
                        String newRemainingEstimateMode, Integer newCustomRemainingEstimateMinutes) {
        this.timeLogId = timeLogId;
        this.issueId = issueId;
        this.action = action;
        this.userId = userId;
        this.userName = userName;
        this.timestamp = Instant.now();
        this.previousTimeSpentMinutes = previousTimeSpentMinutes;
        this.previousDescription = previousDescription;
        this.previousWorkDate = previousWorkDate;
        this.newTimeSpentMinutes = newTimeSpentMinutes;
        this.newDescription = newDescription;
        this.newWorkDate = newWorkDate;
        this.previousRemainingEstimateMode = previousRemainingEstimateMode;
        this.previousCustomRemainingEstimateMinutes = previousCustomRemainingEstimateMinutes;
        this.newRemainingEstimateMode = newRemainingEstimateMode;
        this.newCustomRemainingEstimateMinutes = newCustomRemainingEstimateMinutes;
    }

    public String getId() { return id != null ? id.toHexString() : null; }
    public ObjectId getObjectId() { return id; }
    public void setId(ObjectId id) { this.id = id; }
    public String getTimeLogId() { return timeLogId; }
    public String getIssueId() { return issueId; }
    public String getAction() { return action; }
    public String getUserId() { return userId; }
    public String getUserName() { return userName; }
    public Instant getTimestamp() { return timestamp; }
    public Integer getPreviousTimeSpentMinutes() { return previousTimeSpentMinutes; }
    public String getPreviousDescription() { return previousDescription; }
    public String getPreviousWorkDate() { return previousWorkDate; }
    public Integer getNewTimeSpentMinutes() { return newTimeSpentMinutes; }
    public String getNewDescription() { return newDescription; }
    public String getNewWorkDate() { return newWorkDate; }
    public String getPreviousRemainingEstimateMode() { return previousRemainingEstimateMode; }
    public Integer getPreviousCustomRemainingEstimateMinutes() { return previousCustomRemainingEstimateMinutes; }
    public String getNewRemainingEstimateMode() { return newRemainingEstimateMode; }
    public Integer getNewCustomRemainingEstimateMinutes() { return newCustomRemainingEstimateMinutes; }
    public String getFieldName() { return fieldName; }
    public String getPreviousValue() { return previousValue; }
    public String getNewValue() { return newValue; }
}
