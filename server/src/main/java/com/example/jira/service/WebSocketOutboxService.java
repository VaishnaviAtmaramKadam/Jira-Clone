package com.example.jira.service;

import com.example.jira.model.Issue;
import com.example.jira.model.Notification;
import com.example.jira.model.Project;
import com.example.jira.model.Sprint;
import com.example.jira.model.WebSocketOutboxEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class WebSocketOutboxService {

    private final WebSocketOutboxStore store;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public WebSocketOutboxService(WebSocketOutboxStore store) {
        this.store = store;
    }

    public void recordIssueEvent(String eventType, String projectId, Object payload) {
        enqueue("ISSUE", eventType, projectId, null, payload);
    }

    public void recordSprintEvent(String eventType, String projectId, Object payload) {
        enqueue("SPRINT", eventType, projectId, null, payload);
    }

    public void recordProjectEvent(String eventType, String projectId, Project payload) {
        enqueue("PROJECT", eventType, projectId, null, payload);
    }

    public void recordNotification(String recipientUserId, Notification payload) {
        enqueue("NOTIFICATION", "NOTIFICATION_CREATED", null, recipientUserId, payload);
    }

    private void enqueue(
            String destinationType,
            String eventType,
            String projectId,
            String recipientUserId,
            Object payload) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("WebSocket outbox records must be written inside the mutation transaction");
        }
        if (eventType == null || eventType.isBlank() || payload == null
                || ("NOTIFICATION".equals(destinationType)
                ? recipientUserId == null || recipientUserId.isBlank()
                : projectId == null || projectId.isBlank())) {
            throw new IllegalArgumentException("Invalid WebSocket outbox event");
        }

        WebSocketOutboxEvent event = new WebSocketOutboxEvent();
        event.setEventId(UUID.randomUUID().toString());
        event.setDestinationType(destinationType);
        event.setEventType(eventType);
        event.setAggregateKey("NOTIFICATION".equals(destinationType)
                ? "USER:" + recipientUserId
                : "PROJECT:" + projectId);
        event.setProjectId(projectId);
        event.setRecipientUserId(recipientUserId);
        try {
            event.setPayloadJson(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize WebSocket outbox payload", e);
        }
        Instant now = Instant.now();
        event.setStatus("PENDING");
        event.setAttempts(0);
        event.setCreatedAt(now);
        event.setNextAttemptAt(now);
        store.enqueue(event);
    }
}
