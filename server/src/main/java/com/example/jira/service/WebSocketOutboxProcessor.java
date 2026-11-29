package com.example.jira.service;

import com.example.jira.model.Notification;
import com.example.jira.model.WebSocketOutboxEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Periodically processes pending {@link WebSocketOutboxEvent}s and forwards them via {@link WebSocketBroadcastService}.
 * Currently handles NOTIFICATION events (real‑time in‑app notifications). Other event types can be added as needed.
 */
@Component
public class WebSocketOutboxProcessor {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketOutboxProcessor.class);

    private final WebSocketOutboxStore store;
    private final WebSocketBroadcastService broadcastService;
    private final ObjectMapper objectMapper;

    @Autowired
    public WebSocketOutboxProcessor(WebSocketOutboxStore store,
                                    WebSocketBroadcastService broadcastService) {
        this.store = store;
        this.broadcastService = broadcastService;
        // ObjectMapper configured similarly to the one used in WebSocketOutboxService
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule());
    }

    /**
     * Runs every few seconds (configurable via Spring) and processes pending outbox events.
     */
    @Scheduled(fixedDelay = 5000)
    public void processPendingEvents() {
        Instant now = Instant.now();
        String workerId = UUID.randomUUID().toString();
        WebSocketOutboxEvent event = store.claimNext(now, workerId);
        while (event != null) {
            boolean success = false;
            String failureCode = null;
            try {
                if ("NOTIFICATION".equalsIgnoreCase(event.getDestinationType())) {
                    // Deserialize the notification payload and send it to the user.
                    Notification notif = objectMapper.readValue(event.getPayloadJson(), Notification.class);
                    success = broadcastService.trySendNotification(event.getRecipientUserId(), notif);
                } else {
                    logger.warn("Unsupported outbox destination type '{}' for event {}. Skipping.",
                            event.getDestinationType(), event.getEventId());
                }
            } catch (Exception e) {
                logger.error("Error processing outbox event {}: {}", event.getEventId(), e.getMessage());
                failureCode = e.getClass().getSimpleName();
            }

            if (success) {
                // Mark as published.
                try {
                    store.markPublished(event.getObjectId(), workerId, now);
                } catch (Exception e) {
                    logger.error("Failed to mark outbox event {} as published: {}", event.getEventId(), e.getMessage());
                }
            } else {
                // Record failure (or unsupported type) for retry handling.
                if (failureCode == null) {
                    failureCode = "PROCESSING_FAILURE";
                }
                try {
                    store.recordFailure(event, workerId, now, failureCode);
                } catch (Exception e) {
                    logger.error("Failed to record failure for outbox event {}: {}", event.getEventId(), e.getMessage());
                }
            }
            // Claim next event.
            event = store.claimNext(now, workerId);
        }
    }
}
