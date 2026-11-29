package com.example.jira.service;

import com.example.jira.model.Notification;
import com.example.jira.repository.NotificationRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private WebSocketBroadcastService broadcastService;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(notificationRepository, broadcastService);
    }

    @Test
    void testNotify_Success() {
        Notification savedMock = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task assigned", "issue-1", "proj-1");
        savedMock.setId(new ObjectId());

        when(notificationRepository.save(any(Notification.class))).thenReturn(savedMock);

        Notification result = notificationService.notify("user-1", "user-2", "ISSUE_ASSIGNED", "Task assigned", "issue-1", "proj-1");

        assertNotNull(result);
        assertEquals("user-1", result.getRecipientUserId());
        assertEquals("user-2", result.getActorUserId());
        assertFalse(result.isRead());

        verify(notificationRepository).save(any(Notification.class));
        verify(broadcastService).sendNotification(eq("user-1"), eq(savedMock));
    }

    @Test
    void testNotify_SelfActionSuppressed() {
        // Actor is the same as recipient
        Notification result = notificationService.notify("user-1", "user-1", "ISSUE_STATUS_CHANGED", "Status changed", "issue-1", "proj-1");

        assertNull(result);
        verify(notificationRepository, never()).save(any());
        verify(broadcastService, never()).sendNotification(any(), any());
    }

    @Test
    void testNotify_BlankRecipient_ReturnsNull() {
        Notification result = notificationService.notify("   ", "user-2", "ISSUE_ASSIGNED", "Task assigned", "issue-1", "proj-1");

        assertNull(result);
        verify(notificationRepository, never()).save(any());
        verify(broadcastService, never()).sendNotification(any(), any());
    }

    @Test
    void testGetNotificationsForUser_Success() {
        Notification n1 = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task 1", "issue-1", "proj-1");
        Notification n2 = new Notification("user-1", "user-3", "ISSUE_COMMENTED", "Comment 1", "issue-2", "proj-1");

        when(notificationRepository.findByRecipientUserIdOrderByCreatedAtDesc("user-1")).thenReturn(List.of(n1, n2));

        List<Notification> result = notificationService.getNotificationsForUser("user-1");

        assertEquals(2, result.size());
        verify(notificationRepository).findByRecipientUserIdOrderByCreatedAtDesc("user-1");
    }

    @Test
    void testGetUnreadCountForUser_Success() {
        when(notificationRepository.countByRecipientUserIdAndIsReadFalse("user-1")).thenReturn(5L);

        long count = notificationService.getUnreadCountForUser("user-1");

        assertEquals(5L, count);
        verify(notificationRepository).countByRecipientUserIdAndIsReadFalse("user-1");
    }

    @Test
    void testMarkAsRead_Success() {
        ObjectId notifId = new ObjectId();
        Notification n = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task 1", "issue-1", "proj-1");
        n.setId(notifId);
        n.setRead(false);

        when(notificationRepository.findById(notifId)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Notification result = notificationService.markAsRead(notifId.toHexString(), "user-1");

        assertNotNull(result);
        assertTrue(result.isRead());
        verify(notificationRepository).save(n);
    }

    @Test
    void testMarkAsRead_UnauthorizedUser_ThrowsSecurityException() {
        ObjectId notifId = new ObjectId();
        Notification n = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task 1", "issue-1", "proj-1");
        n.setId(notifId);

        when(notificationRepository.findById(notifId)).thenReturn(Optional.of(n));

        SecurityException ex = assertThrows(SecurityException.class, () ->
                notificationService.markAsRead(notifId.toHexString(), "different-user"));

        assertTrue(ex.getMessage().contains("Forbidden: You cannot modify another user's notification"));
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void testMarkAllAsRead_Success() {
        Notification n1 = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task 1", "issue-1", "proj-1");
        Notification n2 = new Notification("user-1", "user-3", "ISSUE_COMMENTED", "Comment 1", "issue-2", "proj-1");
        n1.setRead(false);
        n2.setRead(false);

        when(notificationRepository.findByRecipientUserIdAndIsReadFalse("user-1")).thenReturn(List.of(n1, n2));

        int count = notificationService.markAllAsRead("user-1");

        assertEquals(2, count);
        assertTrue(n1.isRead());
        assertTrue(n2.isRead());
        verify(notificationRepository).saveAll(anyList());
    }

    @Test
    void testDeleteNotification_Success() {
        ObjectId notifId = new ObjectId();
        Notification n = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task 1", "issue-1", "proj-1");
        n.setId(notifId);

        when(notificationRepository.findById(notifId)).thenReturn(Optional.of(n));

        notificationService.deleteNotification(notifId.toHexString(), "user-1");

        verify(notificationRepository).delete(n);
    }

    @Test
    void testDeleteNotification_UnauthorizedUser_ThrowsSecurityException() {
        ObjectId notifId = new ObjectId();
        Notification n = new Notification("user-1", "user-2", "ISSUE_ASSIGNED", "Task 1", "issue-1", "proj-1");
        n.setId(notifId);

        when(notificationRepository.findById(notifId)).thenReturn(Optional.of(n));

        SecurityException ex = assertThrows(SecurityException.class, () ->
                notificationService.deleteNotification(notifId.toHexString(), "unauthorized-user"));

        assertTrue(ex.getMessage().contains("Forbidden: You cannot delete another user's notification"));
        verify(notificationRepository, never()).delete(any());
    }
}
