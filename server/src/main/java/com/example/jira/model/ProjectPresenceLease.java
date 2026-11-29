package com.example.jira.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "websocket_presence_leases")
@CompoundIndexes({
        @CompoundIndex(name = "presence_project_active_expiry",
                def = "{'projectId': 1, 'active': 1, 'expiresAt': 1}"),
        @CompoundIndex(name = "presence_session_project_active",
                def = "{'sessionKey': 1, 'projectId': 1, 'active': 1}"),
        @CompoundIndex(name = "presence_user_project_active",
                def = "{'userId': 1, 'projectId': 1, 'active': 1}"),
        @CompoundIndex(name = "presence_active_updated",
                def = "{'active': 1, 'updatedAt': 1}")
})
public class ProjectPresenceLease {

    @Id
    private String id;

    private String sessionKey;
    private String subscriptionKey;
    private String userId;
    private String projectId;
    private Instant expiresAt;
    private Instant tokenExpiresAt;
    private Instant updatedAt;
    private boolean active;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public void setSessionKey(String sessionKey) {
        this.sessionKey = sessionKey;
    }

    public String getSubscriptionKey() {
        return subscriptionKey;
    }

    public void setSubscriptionKey(String subscriptionKey) {
        this.subscriptionKey = subscriptionKey;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getTokenExpiresAt() {
        return tokenExpiresAt;
    }

    public void setTokenExpiresAt(Instant tokenExpiresAt) {
        this.tokenExpiresAt = tokenExpiresAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
