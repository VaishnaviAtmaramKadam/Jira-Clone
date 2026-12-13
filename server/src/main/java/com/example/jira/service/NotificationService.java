package com.example.jira.service;

// Cleaned imports
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.jira.model.Notification;
import com.example.jira.model.User;
import com.example.jira.repository.NotificationRepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.EmailService;

@Service
public class NotificationService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final WebSocketBroadcastService broadcastService;
    private final WebSocketOutboxService outboxService;

    @Value("${app.frontend-url:https://jira-clone-rho-amber.vercel.app}")
    private String frontendUrl;

    // Primary constructor used by Spring
    @Autowired
    public NotificationService(
            NotificationRepository notificationRepository,
            @Nullable WebSocketBroadcastService broadcastService,
            @Nullable WebSocketOutboxService outboxService,
            @Nullable EmailService emailService,
            @Nullable UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.broadcastService = broadcastService;
        this.outboxService = outboxService;
        this.emailService = emailService;
        this.userRepository = userRepository;
    }

    // Legacy constructors for backward compatibility (delegate to primary)
    public NotificationService(NotificationRepository notificationRepository,
                               @Nullable WebSocketBroadcastService broadcastService) {
        this(notificationRepository, broadcastService, null, null, null);
    }

    public NotificationService(NotificationRepository notificationRepository,
                               @Nullable WebSocketBroadcastService broadcastService,
                               @Nullable WebSocketOutboxService outboxService) {
        this(notificationRepository, broadcastService, outboxService, null, null);
    }

    @Transactional
    public Notification notify(
            String recipientUserId,
            String actorUserId,
            String type,
            String message,
            String relatedIssueId,
            String projectId) {

        if (recipientUserId == null || recipientUserId.isBlank()) {
            return null;
        }

        String normRecipient = recipientUserId.trim();
        String normActor = actorUserId != null ? actorUserId.trim() : null;

        // Do not create or deliver notifications for deactivated or missing accounts.
        if (userRepository != null) {
            if (!ObjectId.isValid(normRecipient)) {
                logger.debug("Suppressed notification because recipient ID is invalid");
                return null;
            }
            User recipient = userRepository.findById(new ObjectId(normRecipient)).orElse(null);
            if (recipient == null || !recipient.isActive()) {
                logger.debug("Suppressed notification for inactive or missing recipient: {}", normRecipient);
                return null;
            }
        }

        // Prevent self‑notifications except for assignment/unblock
        if (normActor != null && normActor.equalsIgnoreCase(normRecipient)
                && !"ISSUE_ASSIGNED".equalsIgnoreCase(type)
                && !"TASK_UNBLOCKED".equalsIgnoreCase(type)) {
            logger.debug("Suppressed notification to {} because actor is the same user for type: {}", normRecipient, type);
            return null;
        }

        String normalizedType = type != null ? type : "GENERAL";
        String normalizedMessage = message != null ? message : "";

        if (relatedIssueId != null && !relatedIssueId.isBlank()
                && notificationRepository.existsByRecipientUserIdAndTypeAndRelatedIssueIdAndMessageAndCreatedAtAfter(
                        normRecipient, normalizedType, relatedIssueId, normalizedMessage, Instant.now().minusSeconds(60))) {
            logger.debug("Duplicate notification suppressed for recipient: {}, issue: {}, type: {}",
                    normRecipient, relatedIssueId, normalizedType);
            return null;
        }
        Notification notification = new Notification(
                normRecipient,
                normActor,
                normalizedType,
                normalizedMessage,
                relatedIssueId,
                projectId
        );
        notification.setCreatedAt(Instant.now());
        notification.setRead(false);

        Notification saved = notificationRepository.save(notification);
        // Enrich the live WebSocket payload with the actor's display name and profile avatar.
        if (userRepository != null && normActor != null && ObjectId.isValid(normActor)) {
            User actor = userRepository.findById(new ObjectId(normActor)).orElse(null);
            if (actor != null) {
                saved.setSenderName(actor.getName());
                saved.setSenderAvatar(actor.getAvatar());
            }
        }
        logger.info("Saved notification [{}] for recipient: {} (actor: {}, type: {})", saved.getId(), normRecipient, normActor, type);

        // In‑app/WebSocket delivery
        if (broadcastService != null) {
            if (outboxService != null) {
                outboxService.recordNotification(normRecipient, saved);
            } else {
                sendAfterCommit(normRecipient, saved);
            }
        }

        // Email delivery for assignment and mention
        if (emailService != null && ("ISSUE_ASSIGNED".equalsIgnoreCase(type)
                || "USER_MENTIONED".equalsIgnoreCase(type)
                || "ISSUE_COMMENTED".equalsIgnoreCase(type)
                || "DEADLINE_REMINDER".equalsIgnoreCase(type)
                || "SPRINT_STARTED".equalsIgnoreCase(type)
                || "SPRINT_COMPLETED".equalsIgnoreCase(type))) {
            try {
                if (userRepository != null) {
                    User recipient = userRepository.findById(new ObjectId(normRecipient)).orElse(null);
                    if (recipient != null && recipient.isEmailNotificationsEnabled() && recipient.getEmail() != null && !recipient.getEmail().isBlank()) {
                        String subject = "Jira Notification - " + type.replace('_', ' ');
                        String body = "<p>" + escapeHtml(message != null ? message : "") + "</p>";
                        if (relatedIssueId != null && !relatedIssueId.isBlank()) {
                            String appUrl = frontendUrl.replaceAll("/+$", "");
                            String issueUrl = appUrl + "/?selectedIssue=" + relatedIssueId;
                            body += "<p style=\"margin-top:24px;\"><a href=\"" + issueUrl + "\" " +
                                    "style=\"display:inline-block;padding:11px 20px;background:#0052CC;color:#ffffff;" +
                                    "text-decoration:none;border-radius:6px;font-weight:600;\">View in App</a></p>";
                        }
                        emailService.sendEmail(recipient.getEmail(), subject, body);
                    }
                }
            } catch (Exception e) {
                logger.warn("Email sending failed for notification {}: {}", saved.getId(), e.getMessage());
            }
        }

        return saved;
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("\u0027", "&#39;");
    }

    private void sendAfterCommit(String recipientUserId, Notification notification) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    broadcastService.sendNotification(recipientUserId, notification);
                }
            });
        } else {
            broadcastService.sendNotification(recipientUserId, notification);
        }
    }

    public List<Notification> getNotificationsForUser(String userId) {
        if (userId == null || userId.isBlank()) {
            return Collections.emptyList();
        }
        return notificationRepository.findByRecipientUserIdOrderByCreatedAtDesc(userId.trim());
    }

    public long getUnreadCountForUser(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        return notificationRepository.countByRecipientUserIdAndIsReadFalse(userId.trim());
    }

    public Notification markAsRead(String notificationId, String userId) {
        if (notificationId == null || !ObjectId.isValid(notificationId)) {
            throw new IllegalArgumentException("Invalid notification ID");
        }
        if (userId == null || userId.isBlank()) {
            throw new SecurityException("Unauthorized: Valid user ID required");
        }
        Notification notification = notificationRepository.findById(new ObjectId(notificationId))
                .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if (!notification.getRecipientUserId().equalsIgnoreCase(userId.trim())) {
            throw new SecurityException("Forbidden: You cannot modify another user's notification");
        }
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    public int markAllAsRead(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new SecurityException("Unauthorized: Valid user ID required");
        }
        List<Notification> unread = notificationRepository.findByRecipientUserIdAndIsReadFalse(userId.trim());
        for (Notification n : unread) {
            n.setRead(true);
        }
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    public void deleteNotification(String notificationId, String userId) {
        if (notificationId == null || !ObjectId.isValid(notificationId)) {
            throw new IllegalArgumentException("Invalid notification ID");
        }
        if (userId == null || userId.isBlank()) {
            throw new SecurityException("Unauthorized: Valid user ID required");
        }
        Notification notification = notificationRepository.findById(new ObjectId(notificationId))
                .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if (!notification.getRecipientUserId().equalsIgnoreCase(userId.trim())) {
            throw new SecurityException("Forbidden: You cannot delete another user's notification");
        }
        notificationRepository.delete(notification);
    }
}
