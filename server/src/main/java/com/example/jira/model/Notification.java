package com.example.jira.model;

import java.time.Instant;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.mapping.Document;
import com.fasterxml.jackson.annotation.JsonProperty;

@Document(collection = "notifications")
public class Notification {

    @Id
    private ObjectId id;

    private String recipientUserId;
    private String actorUserId;
    private String type;
    private String message;
    private String relatedIssueId;
    private String projectId;

    @Transient
    private String senderName;
    @Transient
    private String senderAvatar;

    @JsonProperty("isRead")
    private boolean isRead = false;
    private Instant createdAt = Instant.now();

    public Notification() {
    }

    public Notification(String recipientUserId, String actorUserId, String type, String message, String relatedIssueId, String projectId) {
        this.recipientUserId = recipientUserId;
        this.actorUserId = actorUserId;
        this.type = type;
        this.message = message;
        this.relatedIssueId = relatedIssueId;
        this.projectId = projectId;
        this.isRead = false;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id != null ? id.toHexString() : null;
    }

    public String getNotificationId() {
        return getId();
    }

    public void setId(ObjectId id) {
        this.id = id;
    }

    public String getRecipientUserId() {
        return recipientUserId;
    }

    public void setRecipientUserId(String recipientUserId) {
        this.recipientUserId = recipientUserId;
    }

    public String getActorUserId() {
        return actorUserId;
    }

    public void setActorUserId(String actorUserId) {
        this.actorUserId = actorUserId;
    }

    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderAvatar() { return senderAvatar; }
    public void setSenderAvatar(String senderAvatar) { this.senderAvatar = senderAvatar; }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getRelatedIssueId() {
        return relatedIssueId;
    }

    public void setRelatedIssueId(String relatedIssueId) {
        this.relatedIssueId = relatedIssueId;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    @JsonProperty("isRead")
    public boolean isRead() {
        return isRead;
    }

    @JsonProperty("isRead")
    public void setRead(boolean read) {
        isRead = read;
    }

    @JsonProperty("read")
    public boolean getRead() {
        return isRead;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
