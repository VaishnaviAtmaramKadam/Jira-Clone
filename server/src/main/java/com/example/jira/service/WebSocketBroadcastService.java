package com.example.jira.service;

import com.example.jira.dto.WebSocketEvent;
import com.example.jira.dto.ProjectPresenceSnapshot;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.Sprint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;
import java.util.UUID;

@Service
public class WebSocketBroadcastService {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketBroadcastService.class);

    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketBroadcastService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void broadcastIssueCreated(Issue issue) {
        if (issue == null || issue.getProjectId() == null) {
            return;
        }
        broadcastIssueEvent("ISSUE_CREATED", issue.getProjectId(), issue);
    }

    public void broadcastIssueUpdated(Issue issue) {
        if (issue == null || issue.getProjectId() == null) {
            return;
        }
        broadcastIssueEvent("ISSUE_UPDATED", issue.getProjectId(), issue);
    }

    public void broadcastIssueDeleted(String projectId, String issueId) {
        if (projectId == null || issueId == null) {
            return;
        }
        broadcastIssueEvent("ISSUE_DELETED", projectId, Map.of("id", issueId, "issueId", issueId));
    }

    public void broadcastSprintCreated(Sprint sprint) {
        if (sprint == null || sprint.getProjectId() == null) {
            return;
        }
        broadcastSprintEvent("SPRINT_CREATED", sprint.getProjectId(), sprint);
    }

    public void broadcastSprintUpdated(Sprint sprint) {
        if (sprint == null || sprint.getProjectId() == null) {
            return;
        }
        broadcastSprintEvent("SPRINT_UPDATED", sprint.getProjectId(), sprint);
    }

    public void broadcastSprintDeleted(String projectId, String sprintId) {
        if (projectId == null || sprintId == null) {
            return;
        }
        broadcastSprintEvent("SPRINT_DELETED", projectId, Map.of("id", sprintId, "sprintId", sprintId));
    }

    public void broadcastProjectUpdated(Project project) {
        if (project == null || project.getId() == null) {
            return;
        }
        broadcastProjectEvent("PROJECT_UPDATED", project.getId(), project);
    }

    public void sendProjectAccessRevoked(String recipientUserId, String projectId) {
        if (recipientUserId == null || recipientUserId.isBlank()
                || projectId == null || projectId.isBlank()) {
            return;
        }
        try {
            messagingTemplate.convertAndSend(
                    "/topic/user/" + recipientUserId.trim() + "/access",
                    (Object) Map.of("eventType", "PROJECT_ACCESS_REVOKED", "projectId", projectId));
        } catch (Exception e) {
            logger.error("Failed to send project access revocation for project {}: {}",
                    projectId, e.getMessage());
        }
    }

    public boolean broadcastPresenceSnapshot(ProjectPresenceSnapshot snapshot) {
        if (snapshot == null || snapshot.projectId() == null || snapshot.projectId().isBlank()) {
            return false;
        }
        try {
            messagingTemplate.convertAndSend(
                    "/topic/project/" + snapshot.projectId() + "/presence", (Object) snapshot);
            return true;
        } catch (Exception e) {
            logger.error("Failed to broadcast project presence for project {}: {}",
                    snapshot.projectId(), e.getMessage());
            return false;
        }
    }

    public void broadcastIssueEvent(String eventType, String projectId, Object payload) {
        broadcastIssueEvent(UUID.randomUUID().toString(), eventType, projectId, payload);
    }

    public boolean broadcastIssueEvent(String eventId, String eventType, String projectId, Object payload) {
        if (projectId == null || projectId.isBlank()) {
            return false;
        }
        try {
            WebSocketEvent event = createEvent(eventId, eventType, projectId, payload);
            String destination = "/topic/project/" + projectId + "/issues";
            // Send after transaction commit to keep outbox consistent
            executeAfterCommit(() -> messagingTemplate.convertAndSend(destination, event));
            logger.info("Broadcast {} to {}", eventType, destination);
            return true;
        } catch (Exception e) {
            logger.error("Failed to broadcast issue event {}: {}", eventType, e.getClass().getSimpleName());
            return false;
        }
    }

    public void broadcastSprintEvent(String eventType, String projectId, Object payload) {
        broadcastSprintEvent(UUID.randomUUID().toString(), eventType, projectId, payload);
    }

    public boolean broadcastSprintEvent(String eventId, String eventType, String projectId, Object payload) {
        if (projectId == null || projectId.isBlank()) {
            return false;
        }
        try {
            WebSocketEvent event = createEvent(eventId, eventType, projectId, payload);
            String destination = "/topic/project/" + projectId + "/sprints";
            // Send after transaction commit to keep outbox consistent
            executeAfterCommit(() -> messagingTemplate.convertAndSend(destination, event));
            logger.info("Broadcast {} to {}", eventType, destination);
            return true;
        } catch (Exception e) {
            logger.error("Failed to broadcast sprint event {}: {}", eventType, e.getClass().getSimpleName());
            return false;
        }
    }

    public void broadcastProjectEvent(String eventType, String projectId, Object payload) {
        broadcastProjectEvent(UUID.randomUUID().toString(), eventType, projectId, payload);
    }

    public boolean broadcastProjectEvent(String eventId, String eventType, String projectId, Object payload) {
        if (projectId == null || projectId.isBlank()) {
            return false;
        }
        try {
            WebSocketEvent event = createEvent(eventId, eventType, projectId, payload);
            String destination = "/topic/project/" + projectId;
            // Send after transaction commit to keep outbox consistent
            executeAfterCommit(() -> messagingTemplate.convertAndSend(destination, event));
            logger.info("Broadcast {} to {}", eventType, destination);
            return true;
        } catch (Exception e) {
            logger.error("Failed to broadcast project event {}: {}", eventType, e.getClass().getSimpleName());
            return false;
        }
    }

    public void sendNotification(String recipientUserId, Object notification) {
        trySendNotification(recipientUserId, notification);
    }

    public boolean trySendNotification(String recipientUserId, Object notification) {
        if (recipientUserId == null || recipientUserId.isBlank() || notification == null) {
            return false;
        }
        try {
            String destination = "/topic/user/" + recipientUserId.trim() + "/notifications";
            messagingTemplate.convertAndSend(destination, notification);
            logger.info("Sent real-time notification to {}", destination);
            return true;
        } catch (Exception e) {
            logger.error("Failed to send real-time notification to {}: {}",
                    recipientUserId, e.getClass().getSimpleName());
            return false;
        }
    }

    private void executeAfterCommit(Runnable runnable) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runnable.run();
                }
                // other callbacks default no‑op
            });
        } else {
            // No transaction active – send immediately
            runnable.run();
        }
    }

    private WebSocketEvent createEvent(String eventId, String eventType, String projectId, Object payload) {
        WebSocketEvent event = new WebSocketEvent(eventType, projectId, payload);
        if (eventId != null && !eventId.isBlank()) {
            event.setEventId(eventId);
        }
        return event;
    }
}
