package com.example.jira.service;

import com.example.jira.model.WebSocketOutboxEvent;
import com.example.jira.model.Notification;
import com.example.jira.repository.NotificationRepository;
import java.time.Instant;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WebSocketOutboxDispatcherTest {

    private WebSocketOutboxStore store;
    private WebSocketBroadcastService broadcastService;
    private NotificationRepository notificationRepository;
    private WebSocketOutboxDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        store = mock(WebSocketOutboxStore.class);
        broadcastService = mock(WebSocketBroadcastService.class);
        notificationRepository = mock(NotificationRepository.class);
        dispatcher = new WebSocketOutboxDispatcher(store, broadcastService, notificationRepository);
    }

    @Test
    void dispatchUsesPersistedEventIdAndMarksOnlySuccessfulPublication() {
        WebSocketOutboxEvent event = event();
        when(store.claimNext(any(), anyString())).thenReturn(event);
        when(store.markPublished(any(), anyString(), any())).thenReturn(true);
        when(broadcastService.broadcastIssueEvent(
                eq(event.getEventId()), eq("ISSUE_UPDATED"), eq("project-id"), any()))
                .thenReturn(true);

        dispatcher.dispatchOne();

        verify(store).markPublished(eq(event.getObjectId()), anyString(), any(Instant.class));
        verify(store, never()).recordFailure(any(), anyString(), any(), anyString());
    }

    @Test
    void publisherFailureIsPersistedForBoundedRetry() {
        WebSocketOutboxEvent event = event();
        when(store.claimNext(any(), anyString())).thenReturn(event);
        when(store.recordFailure(any(), anyString(), any(), anyString())).thenReturn(true);
        when(broadcastService.broadcastIssueEvent(
                eq(event.getEventId()), eq("ISSUE_UPDATED"), eq("project-id"), any()))
                .thenReturn(false);

        dispatcher.dispatchOne();

        verify(store).recordFailure(eq(event), anyString(), any(Instant.class), eq("PUBLISH_FAILED"));
        verify(store, never()).markPublished(any(), anyString(), any());
    }

    @Test
    void deletedNotificationIsNotReplayedFromItsStaleOutboxSnapshot() {
        ObjectId notificationId = new ObjectId();
        WebSocketOutboxEvent event = event();
        event.setDestinationType("NOTIFICATION");
        event.setRecipientUserId("recipient-id");
        event.setPayloadJson("{\"id\":\"" + notificationId.toHexString() + "\"}");
        when(store.claimNext(any(), anyString())).thenReturn(event);
        when(store.markPublished(any(), anyString(), any())).thenReturn(true);

        dispatcher.dispatchOne();

        verify(store).markPublished(eq(event.getObjectId()), anyString(), any(Instant.class));
        verify(broadcastService, never()).trySendNotification(anyString(), any());
    }

    @Test
    void notificationDispatchUsesCurrentPersistedNotification() {
        ObjectId notificationId = new ObjectId();
        Notification notification = new Notification(
                "recipient-id", "actor-id", "ISSUE_ASSIGNED", "Assigned", null, "project-id");
        notification.setId(notificationId);
        WebSocketOutboxEvent event = event();
        event.setDestinationType("NOTIFICATION");
        event.setRecipientUserId("recipient-id");
        event.setPayloadJson("{\"id\":\"" + notificationId.toHexString() + "\"}");
        when(store.claimNext(any(), anyString())).thenReturn(event);
        when(store.markPublished(any(), anyString(), any())).thenReturn(true);
        when(notificationRepository.findById(notificationId)).thenReturn(java.util.Optional.of(notification));
        when(broadcastService.trySendNotification("recipient-id", notification)).thenReturn(true);

        dispatcher.dispatchOne();

        verify(broadcastService).trySendNotification("recipient-id", notification);
        verify(store).markPublished(eq(event.getObjectId()), anyString(), any(Instant.class));
    }

    private static WebSocketOutboxEvent event() {
        WebSocketOutboxEvent event = new WebSocketOutboxEvent();
        event.setId(new ObjectId());
        event.setEventId("stable-event-id");
        event.setDestinationType("ISSUE");
        event.setEventType("ISSUE_UPDATED");
        event.setProjectId("project-id");
        event.setPayloadJson("{\"id\":\"issue-id\"}");
        event.setStatus("PROCESSING");
        event.setAttempts(1);
        return event;
    }
}
