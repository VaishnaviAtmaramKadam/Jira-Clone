package com.example.jira.controller;

import com.example.jira.model.Notification;
import com.example.jira.service.JwtService;
import com.example.jira.service.NotificationService;
import com.example.jira.repository.UserRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock
    private NotificationService notificationService;

    @Mock
    private JwtService jwtService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private NotificationController notificationController;

    private final String validToken = "valid-token";
    private final String authHeader = "Bearer " + validToken;
    private final String userId = "user-123";

    @BeforeEach
    void setUp() {
        notificationController = new NotificationController(notificationService, jwtService, userRepository);
    }

    private void mockAuth() {
        when(jwtService.validateToken(validToken)).thenReturn(true);
        when(jwtService.extractUserId(validToken)).thenReturn(userId);
    }

    @Test
    void testGetNotifications_Success() {
        mockAuth();
        Notification n = new Notification(userId, "actor-1", "ISSUE_ASSIGNED", "Assigned", "issue-1", "proj-1");
        when(notificationService.getNotificationsForUser(userId)).thenReturn(List.of(n));

        List<Map<String, Object>> result = notificationController.getNotifications(authHeader);

        assertNotNull(result);
        assertEquals(1, result.size());
        verify(notificationService).getNotificationsForUser(userId);
    }

    @Test
    void testGetNotifications_MissingAuth_ThrowsSecurityException() {
        assertThrows(SecurityException.class, () ->
                notificationController.getNotifications(null));
        verify(notificationService, never()).getNotificationsForUser(any());
    }

    @Test
    void testGetUnreadCount_Success() {
        mockAuth();
        when(notificationService.getUnreadCountForUser(userId)).thenReturn(3L);

        Map<String, Object> result = notificationController.getUnreadCount(authHeader);

        assertNotNull(result);
        assertEquals(3L, result.get("count"));
        verify(notificationService).getUnreadCountForUser(userId);
    }

    @Test
    void testMarkAsRead_Success() {
        mockAuth();
        String notifId = new ObjectId().toHexString();
        Notification n = new Notification(userId, "actor-1", "ISSUE_ASSIGNED", "Assigned", "issue-1", "proj-1");
        n.setRead(true);
        when(notificationService.markAsRead(notifId, userId)).thenReturn(n);

        Notification result = notificationController.markAsRead(notifId, authHeader);

        assertNotNull(result);
        assertTrue(result.isRead());
        verify(notificationService).markAsRead(notifId, userId);
    }

    @Test
    void testMarkAllAsRead_Success() {
        mockAuth();
        when(notificationService.markAllAsRead(userId)).thenReturn(4);

        Map<String, Object> result = notificationController.markAllAsRead(authHeader);

        assertNotNull(result);
        assertEquals(4, result.get("count"));
        verify(notificationService).markAllAsRead(userId);
    }

    @Test
    void testDeleteNotification_Success() {
        mockAuth();
        String notifId = new ObjectId().toHexString();

        ResponseEntity<Map<String, String>> response = notificationController.deleteNotification(notifId, authHeader);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("Notification deleted successfully", response.getBody().get("message"));
        verify(notificationService).deleteNotification(notifId, userId);
    }

    @Test
    void testExceptionHandler_SecurityException_Unauthorized() {
        SecurityException ex = new SecurityException("Unauthorized: Valid token required");
        ResponseEntity<Map<String, String>> response = notificationController.handleSecurityException(ex);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertTrue(response.getBody().get("message").contains("Unauthorized"));
    }

    @Test
    void testExceptionHandler_SecurityException_Forbidden() {
        SecurityException ex = new SecurityException("Forbidden: You cannot modify another user's notification");
        ResponseEntity<Map<String, String>> response = notificationController.handleSecurityException(ex);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertTrue(response.getBody().get("message").contains("Forbidden"));
    }
}
