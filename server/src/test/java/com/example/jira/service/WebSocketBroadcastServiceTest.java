package com.example.jira.service;

import com.example.jira.dto.CollaboratorPresence;
import com.example.jira.dto.ProjectPresenceSnapshot;
import com.example.jira.dto.WebSocketEvent;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.Sprint;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketBroadcastServiceTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private WebSocketBroadcastService broadcastService;

    @BeforeEach
    void setUp() {
        broadcastService = new WebSocketBroadcastService(messagingTemplate);
    }

    @Test
    void testBroadcastIssueCreated() {
        Issue issue = new Issue();
        issue.setId(new ObjectId());
        issue.setTitle("New Task");
        issue.setProjectId("proj-123");

        broadcastService.broadcastIssueCreated(issue);

        ArgumentCaptor<WebSocketEvent> eventCaptor = ArgumentCaptor.forClass(WebSocketEvent.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/project/proj-123/issues"), eventCaptor.capture());

        WebSocketEvent captured = eventCaptor.getValue();
        assertEquals("ISSUE_CREATED", captured.getEventType());
        assertEquals("proj-123", captured.getProjectId());
        assertEquals(issue, captured.getPayload());
        assertNotNull(captured.getEventId());
        assertTrue(captured.getTimestamp() > 0);
    }

    @Test
    void testBroadcastIssueUpdated() {
        Issue issue = new Issue();
        issue.setId(new ObjectId());
        issue.setTitle("Updated Task");
        issue.setProjectId("proj-456");

        broadcastService.broadcastIssueUpdated(issue);

        ArgumentCaptor<WebSocketEvent> eventCaptor = ArgumentCaptor.forClass(WebSocketEvent.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/project/proj-456/issues"), eventCaptor.capture());

        WebSocketEvent captured = eventCaptor.getValue();
        assertEquals("ISSUE_UPDATED", captured.getEventType());
        assertEquals("proj-456", captured.getProjectId());
        assertEquals(issue, captured.getPayload());
    }

    @Test
    void testBroadcastIssueDeleted() {
        broadcastService.broadcastIssueDeleted("proj-789", "issue-999");

        ArgumentCaptor<WebSocketEvent> eventCaptor = ArgumentCaptor.forClass(WebSocketEvent.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/project/proj-789/issues"), eventCaptor.capture());

        WebSocketEvent captured = eventCaptor.getValue();
        assertEquals("ISSUE_DELETED", captured.getEventType());
        assertEquals("proj-789", captured.getProjectId());
        assertTrue(captured.getPayload() instanceof Map);
        Map<?, ?> map = (Map<?, ?>) captured.getPayload();
        assertEquals("issue-999", map.get("id"));
    }

    @Test
    void testBroadcastSprintEvents() {
        Sprint sprint = new Sprint();
        sprint.setId(new ObjectId());
        sprint.setName("Sprint 1");
        sprint.setProjectId("proj-101");

        broadcastService.broadcastSprintCreated(sprint);
        verify(messagingTemplate).convertAndSend(eq("/topic/project/proj-101/sprints"), any(WebSocketEvent.class));

        broadcastService.broadcastSprintUpdated(sprint);
        verify(messagingTemplate, times(2)).convertAndSend(eq("/topic/project/proj-101/sprints"), any(WebSocketEvent.class));

        broadcastService.broadcastSprintDeleted("proj-101", "sprint-1");
        verify(messagingTemplate, times(3)).convertAndSend(eq("/topic/project/proj-101/sprints"), any(WebSocketEvent.class));
    }

    @Test
    void testBroadcastProjectUpdated() {
        Project project = new Project();
        project.setId(new ObjectId());
        project.setName("Main Project");

        broadcastService.broadcastProjectUpdated(project);
        verify(messagingTemplate).convertAndSend(eq("/topic/project/" + project.getId()), any(WebSocketEvent.class));
    }

    @Test
    void testSendProjectAccessRevoked() {
        String userId = new ObjectId().toHexString();
        String projectId = new ObjectId().toHexString();

        broadcastService.sendProjectAccessRevoked(userId, projectId);

        ArgumentCaptor<Map<String, String>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(messagingTemplate).convertAndSend(
                eq("/topic/user/" + userId + "/access"), (Object) payloadCaptor.capture());
        assertEquals("PROJECT_ACCESS_REVOKED", payloadCaptor.getValue().get("eventType"));
        assertEquals(projectId, payloadCaptor.getValue().get("projectId"));
    }

    @Test
    void broadcastsProjectScopedPresenceSnapshot() {
        String projectId = new ObjectId().toHexString();
        ProjectPresenceSnapshot snapshot = new ProjectPresenceSnapshot(
                "PRESENCE_SNAPSHOT",
                projectId,
                List.of(new CollaboratorPresence(new ObjectId().toHexString(), "Alice")));

        assertTrue(broadcastService.broadcastPresenceSnapshot(snapshot));

        verify(messagingTemplate).convertAndSend(
                eq("/topic/project/" + projectId + "/presence"), eq((Object) snapshot));
    }

    @Test
    void reportsPresenceBroadcastFailureForRetry() {
        ProjectPresenceSnapshot snapshot = new ProjectPresenceSnapshot(
                "PRESENCE_SNAPSHOT", new ObjectId().toHexString(), java.util.List.of());
        doThrow(new IllegalStateException("broker unavailable"))
                .when(messagingTemplate).convertAndSend(anyString(), any(Object.class));

        assertFalse(broadcastService.broadcastPresenceSnapshot(snapshot));
    }

    @Test
    void outboxBroadcastPreservesStableEventIdAndReportsBrokerFailure() {
        String eventId = "durable-event-id";
        assertTrue(broadcastService.broadcastIssueEvent(
                eventId, "ISSUE_UPDATED", "project-outbox", Map.of("id", "issue-1")));

        ArgumentCaptor<WebSocketEvent> eventCaptor = ArgumentCaptor.forClass(WebSocketEvent.class);
        verify(messagingTemplate).convertAndSend(
                eq("/topic/project/project-outbox/issues"), eventCaptor.capture());
        assertEquals(eventId, eventCaptor.getValue().getEventId());

        doThrow(new IllegalStateException("broker unavailable"))
                .when(messagingTemplate).convertAndSend(anyString(), any(Object.class));
        assertFalse(broadcastService.broadcastSprintEvent(
                "retry-event", "SPRINT_UPDATED", "project-outbox", Map.of("id", "sprint-1")));
    }

    @Test
    void testNullOrBlankSafe() {
        broadcastService.broadcastIssueCreated(null);
        broadcastService.broadcastIssueUpdated(null);
        broadcastService.broadcastIssueDeleted(null, null);
        broadcastService.broadcastSprintCreated(null);
        broadcastService.broadcastSprintUpdated(null);
        broadcastService.broadcastSprintDeleted(null, null);
        broadcastService.broadcastProjectUpdated(null);

        verifyNoInteractions(messagingTemplate);
    }
}
