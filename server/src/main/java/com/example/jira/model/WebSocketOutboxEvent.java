package com.example.jira.model;

import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * MongoDB document that represents a WebSocket outbox event.
 * It stores the minimal fields required by the outbox integration tests.
 */
@Document(collection = "websocket_outbox")
public class WebSocketOutboxEvent {

    // MongoDB identifier
    @Id
    private ObjectId id;

    // Stable identifier used by the dispatcher and broadcast service
    private String eventId;

    // Type of destination – e.g. "ISSUE" or "NOTIFICATION"
    private String destinationType;

    // Event type name – e.g. "ISSUE_UPDATED"
    private String eventType;

    // A key that groups events for the same aggregate (used for ordering)
    private String aggregateKey;

    // Project identifier the event belongs to
    private String projectId;

    // For NOTIFICATION events – the target user id
    private String recipientUserId;

    // JSON payload (already serialised by the service layer)
    private String payloadJson;

    // Processing status – one of PENDING, PROCESSING, PUBLISHED, DEAD
    private String status;

    // Number of attempts made to publish this event
    private int attempts;

    // Timestamps used for ordering and retry logic
    private Instant createdAt;
    private Instant nextAttemptAt;

    // Lease handling fields (used by the outbox store)
    private String leaseOwner;
    private Instant leaseUntil;

    // Publication metadata
    private Instant publishedAt;
    private String lastFailureCode;

    // ----- Getters & Setters -----
    public ObjectId getId() {
        return id;
    }

    public void setId(ObjectId id) {
        this.id = id;
    }

    /**
     * Convenience alias used by the outbox store/dispatcher that expect a
     * {@code getObjectId()} method. It simply returns the Mongo {@code _id}.
     */
    public ObjectId getObjectId() {
        return id;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getDestinationType() {
        return destinationType;
    }

    public void setDestinationType(String destinationType) {
        this.destinationType = destinationType;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getAggregateKey() {
        return aggregateKey;
    }

    public void setAggregateKey(String aggregateKey) {
        this.aggregateKey = aggregateKey;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public String getRecipientUserId() {
        return recipientUserId;
    }

    public void setRecipientUserId(String recipientUserId) {
        this.recipientUserId = recipientUserId;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public void setPayloadJson(String payloadJson) {
        this.payloadJson = payloadJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public void setNextAttemptAt(Instant nextAttemptAt) {
        this.nextAttemptAt = nextAttemptAt;
    }

    // ----- Lease fields -----
    public String getLeaseOwner() {
        return leaseOwner;
    }

    public void setLeaseOwner(String leaseOwner) {
        this.leaseOwner = leaseOwner;
    }

    public Instant getLeaseUntil() {
        return leaseUntil;
    }

    public void setLeaseUntil(Instant leaseUntil) {
        this.leaseUntil = leaseUntil;
    }

    // ----- Publication fields -----
    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public String getLastFailureCode() {
        return lastFailureCode;
    }

    public void setLastFailureCode(String lastFailureCode) {
        this.lastFailureCode = lastFailureCode;
    }
}
