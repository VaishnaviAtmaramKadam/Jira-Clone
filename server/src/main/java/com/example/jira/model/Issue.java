package com.example.jira.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnore;

@Document(collection = "issues")
public class Issue {

    @Id
    private ObjectId id;

    private String key;
    private String title;
    private String description;
    private String type;
    private String status;
    private String priority;

    private String projectId;
    private String sprintId;

    // Due Date / Deadline
    private LocalDate dueDate;

    private String reporterId;
    private String assigneeId;

    // Parent and Subtask
    private String parentIssueId;

    // Task dependencies
    private List<String> dependencyIssueIds = new ArrayList<>();

    // Time tracking
    private Integer originalEstimateMinutes = 0;
    private Integer remainingEstimateMinutes = 0;
    private Integer timeSpentMinutes = 0;
    private List<TimeLog> timeLogs = new ArrayList<>();
    private List<Attachment> attachments = new ArrayList<>();
    private Integer timeLogSequence = 0;
    private Integer remainingEstimateBaselineSequence;
    private Integer remainingEstimateBaselineMinutes;

    private int order;

    private List<String> comments = new ArrayList<>();

    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    // ID methods
    public String getId() {
        return id != null ? id.toHexString() : null;
    }

    public ObjectId getObjectId() {
        return id;
    }

    public void setId(ObjectId id) {
        this.id = id;
    }

    // Key
    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    // Title
    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    // Description
    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    // Type
    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    // Status
    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    // Priority
    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    // Project
    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    // Sprint
    @JsonIgnore
    private transient boolean sprintIdExplicitlySet = false;

    public String getSprintId() {
        return sprintId;
    }

    public void setSprintId(String sprintId) {
        this.sprintId = sprintId;
        this.sprintIdExplicitlySet = true;
    }

    @JsonIgnore
    public boolean isSprintIdExplicitlySet() {
        return sprintIdExplicitlySet;
    }

    // Reporter
    public String getReporterId() {
        return reporterId;
    }

    public void setReporterId(String reporterId) {
        this.reporterId = reporterId;
    }

    // Assignee
    public String getAssigneeId() {
        return assigneeId;
    }

    public void setAssigneeId(String assigneeId) {
        this.assigneeId = assigneeId;
    }

    // Parent issue
    public String getParentIssueId() {
        return parentIssueId;
    }

    public void setParentIssueId(String parentIssueId) {
        this.parentIssueId = parentIssueId;
    }

    // Dependencies
    public List<String> getDependencyIssueIds() {
        if (dependencyIssueIds == null) {
            dependencyIssueIds = new ArrayList<>();
        }
        return dependencyIssueIds;
    }

    public void setDependencyIssueIds(List<String> dependencyIssueIds) {
        this.dependencyIssueIds = dependencyIssueIds == null
                ? new ArrayList<>()
                : new ArrayList<>(dependencyIssueIds);
    }

    // Order
    public int getOrder() {
        return order;
    }

    public void setOrder(int order) {
        this.order = order;
    }

    // Comments
    public List<String> getComments() {
        return comments;
    }

    public void setComments(List<String> comments) {
        this.comments = comments == null
                ? new ArrayList<>()
                : comments;
    }

    // Created date
    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    // Updated date
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    // Time Tracking Getters & Setters
    public Integer getOriginalEstimateMinutes() {
        return originalEstimateMinutes != null ? originalEstimateMinutes : 0;
    }

    public void setOriginalEstimateMinutes(Integer originalEstimateMinutes) {
        this.originalEstimateMinutes = originalEstimateMinutes != null ? originalEstimateMinutes : 0;
    }

    public Integer getRemainingEstimateMinutes() {
        return remainingEstimateMinutes != null ? remainingEstimateMinutes : 0;
    }

    public void setRemainingEstimateMinutes(Integer remainingEstimateMinutes) {
        this.remainingEstimateMinutes = remainingEstimateMinutes != null ? remainingEstimateMinutes : 0;
    }

    public Integer getTimeSpentMinutes() {
        return timeSpentMinutes != null ? timeSpentMinutes : 0;
    }

    public void setTimeSpentMinutes(Integer timeSpentMinutes) {
        this.timeSpentMinutes = timeSpentMinutes != null ? timeSpentMinutes : 0;
    }

    public List<TimeLog> getTimeLogs() {
        if (timeLogs == null) {
            timeLogs = new ArrayList<>();
        }
        return timeLogs;
    }

    public void setTimeLogs(List<TimeLog> timeLogs) {
        this.timeLogs = timeLogs == null ? new ArrayList<>() : new ArrayList<>(timeLogs);
    }

    public List<Attachment> getAttachments() {
        if (attachments == null) {
            attachments = new ArrayList<>();
        }
        return attachments;
    }

    public void setAttachments(List<Attachment> attachments) {
        this.attachments = attachments == null ? new ArrayList<>() : new ArrayList<>(attachments);
    }

    public Integer getTimeLogSequence() {
        return timeLogSequence;
    }

    public void setTimeLogSequence(Integer timeLogSequence) {
        this.timeLogSequence = timeLogSequence;
    }

    public Integer getRemainingEstimateBaselineSequence() {
        return remainingEstimateBaselineSequence;
    }

    public void setRemainingEstimateBaselineSequence(Integer remainingEstimateBaselineSequence) {
        this.remainingEstimateBaselineSequence = remainingEstimateBaselineSequence;
    }

    public Integer getRemainingEstimateBaselineMinutes() {
        return remainingEstimateBaselineMinutes;
    }

    public void setRemainingEstimateBaselineMinutes(Integer remainingEstimateBaselineMinutes) {
        this.remainingEstimateBaselineMinutes = remainingEstimateBaselineMinutes;
    }

    private boolean dueDateExplicitlySet = false;

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
        this.dueDateExplicitlySet = true;
    }

    @JsonIgnore
    public boolean isDueDateExplicitlySet() {
        return dueDateExplicitlySet;
    }

    private LocalDate reminderSentForDueDate;

    public LocalDate getReminderSentForDueDate() {
        return reminderSentForDueDate;
    }

    public void setReminderSentForDueDate(LocalDate reminderSentForDueDate) {
        this.reminderSentForDueDate = reminderSentForDueDate;
    }
}
