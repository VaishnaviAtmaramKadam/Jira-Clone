package com.example.jira.service;

import com.example.jira.model.WebSocketOutboxEvent;
import com.example.jira.model.Notification;
import com.example.jira.repository.NotificationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class WebSocketOutboxDispatcher {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketOutboxDispatcher.class);

    private final WebSocketOutboxStore store;
    private final WebSocketBroadcastService broadcastService;
    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final String workerId = UUID.randomUUID().toString();

    public WebSocketOutboxDispatcher(
            WebSocketOutboxStore store,
            WebSocketBroadcastService broadcastService,
            NotificationRepository notificationRepository) {
        this.store = store;
        this.broadcastService = broadcastService;
        this.notificationRepository = notificationRepository;
    }

    @Scheduled(fixedDelayString = "${app.websocket.outbox.poll-interval-ms:1000}")
    public void dispatchOne() {
        WebSocketOutboxEvent event = store.claimNext(Instant.now(), workerId);
        if (event == null) {
            return;
        }
        dispatchClaimed(event);
    }

    @Scheduled(cron = "0 0 3 * * *")
    public void cleanupProcessedEvents() {
        try {
            long removed = store.cleanup(Instant.now());
            if (removed > 0) {
                logger.info("Removed {} retained WebSocket outbox records", removed);
            }
        } catch (RuntimeException e) {
            logger.error("WebSocket outbox retention cleanup failed ({})", e.getClass().getSimpleName());
        }
    }

    void dispatchClaimed(WebSocketOutboxEvent event) {
        try {
            JsonNode payload = objectMapper.readTree(event.getPayloadJson());
            boolean sent = switch (event.getDestinationType()) {
                case "ISSUE" -> broadcastService.broadcastIssueEvent(
                        event.getEventId(), event.getEventType(), event.getProjectId(), payload);
                case "SPRINT" -> broadcastService.broadcastSprintEvent(
                        event.getEventId(), event.getEventType(), event.getProjectId(), payload);
                case "PROJECT" -> broadcastService.broadcastProjectEvent(
                        event.getEventId(), event.getEventType(), event.getProjectId(), payload);
                case "NOTIFICATION" -> publishCurrentNotification(event, payload);
                default -> false;
            };
            if (sent) {
                if (!store.markPublished(event.getObjectId(), workerId, Instant.now())) {
                    logger.warn("Outbox publication acknowledgement lost for event {}", event.getEventId());
                }
            } else {
                retry(event, "PUBLISH_FAILED");
            }
        } catch (IOException e) {
            retry(event, "INVALID_PAYLOAD");
        } catch (RuntimeException e) {
            logger.error("Outbox dispatch failed for event {} ({})", event.getEventId(),
                    e.getClass().getSimpleName());
            retry(event, e.getClass().getSimpleName());
        }
    }

    private void retry(WebSocketOutboxEvent event, String failureCode) {
        if (!store.recordFailure(event, workerId, Instant.now(), failureCode)) {
            logger.warn("Outbox retry state could not be updated for event {}", event.getEventId());
        }
    }

    private boolean publishCurrentNotification(WebSocketOutboxEvent event, JsonNode payload) {
        String notificationId = payload.path("id").asText(null);
        if (notificationId == null || !ObjectId.isValid(notificationId)) {
            return false;
        }
        Notification notification = notificationRepository.findById(new ObjectId(notificationId)).orElse(null);
        if (notification == null) {
            return true;
        }
        if (!Objects.equals(event.getRecipientUserId(), notification.getRecipientUserId())) {
            return false;
        }
        // Preserve sender details captured in the outbox payload for real-time delivery.
        String senderName = payload.path("senderName").asText(null);
        String senderAvatar = payload.path("senderAvatar").isNull()
                ? null : payload.path("senderAvatar").asText(null);
        if (senderName != null && !senderName.isBlank()) {
            notification.setSenderName(senderName);
        }
        notification.setSenderAvatar(senderAvatar);
        return broadcastService.trySendNotification(event.getRecipientUserId(), notification);
    }
}
