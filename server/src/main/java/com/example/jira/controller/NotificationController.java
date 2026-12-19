package com.example.jira.controller;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import org.bson.types.ObjectId;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.jira.model.Notification;
import com.example.jira.service.JwtService;
import com.example.jira.service.NotificationService;
import com.example.jira.repository.UserRepository;
import com.example.jira.model.User;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final JwtService jwtService;
    private final UserRepository userRepository;

    public NotificationController(NotificationService notificationService, JwtService jwtService, UserRepository userRepository) {
        this.notificationService = notificationService;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    // =========================
    // EXCEPTION HANDLERS
    // =========================
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex) {
        HttpStatus status = ex.getMessage() != null && ex.getMessage().contains("not found")
                ? HttpStatus.NOT_FOUND
                : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
                .body(Map.of("message", ex.getMessage(), "error", ex.getMessage()));
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, String>> handleSecurityException(SecurityException ex) {
        HttpStatus status = ex.getMessage() != null && ex.getMessage().startsWith("Unauthorized")
                ? HttpStatus.UNAUTHORIZED
                : HttpStatus.FORBIDDEN;
        return ResponseEntity.status(status)
                .body(Map.of("message", ex.getMessage(), "error", ex.getMessage()));
    }

    // =========================
    // GET NOTIFICATIONS
    // =========================
    @GetMapping
    public List<Map<String, Object>> getNotifications(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String userId = authenticateAndExtractUserId(authHeader);
        List<Notification> userNotifications = notificationService.getNotificationsForUser(userId);

        // Batch-load sender profiles once instead of querying MongoDB once per notification.
        // This avoids an N+1 database-query pattern when a user has many notifications.
        Set<ObjectId> actorIds = new HashSet<>();
        for (Notification notification : userNotifications) {
            String actorId = notification.getActorUserId();
            if (actorId != null && ObjectId.isValid(actorId)) {
                actorIds.add(new ObjectId(actorId));
            }
        }
        Map<String, User> sendersById = new HashMap<>();
        if (!actorIds.isEmpty()) {
            for (User sender : userRepository.findAllById(actorIds)) {
                if (sender.getId() != null) {
                    sendersById.put(sender.getId().toString(), sender);
                }
            }
        }

        List<Map<String, Object>> response = new ArrayList<>();
        for (Notification notification : userNotifications) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", notification.getId());
            item.put("notificationId", notification.getNotificationId());
            item.put("recipientUserId", notification.getRecipientUserId());
            item.put("actorUserId", notification.getActorUserId());
            item.put("type", notification.getType());
            item.put("message", notification.getMessage());
            item.put("relatedIssueId", notification.getRelatedIssueId());
            item.put("projectId", notification.getProjectId());
            item.put("isRead", notification.isRead());
            item.put("createdAt", notification.getCreatedAt());
            String senderName = "Jira System";
            String senderAvatar = null;
            String actorId = notification.getActorUserId();
            if (actorId != null && ObjectId.isValid(actorId)) {
                User sender = sendersById.get(actorId);
                if (sender != null) {
                    senderName = sender.getName() != null && !sender.getName().isBlank() ? sender.getName() : "Team member";
                    senderAvatar = sender.getAvatar();
                }
            }
            item.put("senderName", senderName);
            item.put("senderAvatar", senderAvatar);
            response.add(item);
        }
        return response;
    }

    // =========================
    // GET UNREAD COUNT
    // =========================
    @GetMapping("/unread-count")
    public Map<String, Object> getUnreadCount(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String userId = authenticateAndExtractUserId(authHeader);
        long count = notificationService.getUnreadCountForUser(userId);
        return Map.of("count", count);
    }

    // =========================
    // MARK AS READ
    // =========================
    @PutMapping("/{id}/read")
    public Notification markAsRead(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String userId = authenticateAndExtractUserId(authHeader);
        return notificationService.markAsRead(id, userId);
    }

    // =========================
    // MARK ALL AS READ
    // =========================
    @PutMapping("/read-all")
    public Map<String, Object> markAllAsRead(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String userId = authenticateAndExtractUserId(authHeader);
        int updatedCount = notificationService.markAllAsRead(userId);
        return Map.of(
                "message", "All notifications marked as read",
                "count", updatedCount
        );
    }

    // =========================
    // DELETE NOTIFICATION
    // =========================
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteNotification(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String userId = authenticateAndExtractUserId(authHeader);
        notificationService.deleteNotification(id, userId);
        return ResponseEntity.ok(Map.of("message", "Notification deleted successfully"));
    }

    private String authenticateAndExtractUserId(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new SecurityException("Unauthorized: Missing Authorization header");
        }
        String token = null;
        if (authHeader.startsWith("Bearer ") || authHeader.startsWith("bearer ")) {
            token = authHeader.substring(7).trim();
        } else {
            token = authHeader.trim();
        }
        if (token == null || !jwtService.validateToken(token)) {
            throw new SecurityException("Unauthorized: Invalid or expired JWT token");
        }
        String userId = jwtService.extractUserId(token);
        if (userId == null || userId.isBlank()) {
            throw new SecurityException("Unauthorized: Token missing subject user ID");
        }
        return userId;
    }
}
