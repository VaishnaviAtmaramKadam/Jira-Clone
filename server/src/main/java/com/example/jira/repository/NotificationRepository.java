package com.example.jira.repository;

import java.util.List;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.repository.MongoRepository;
import com.example.jira.model.Notification;

public interface NotificationRepository extends MongoRepository<Notification, ObjectId> {

    List<Notification> findByRecipientUserIdOrderByCreatedAtDesc(String recipientUserId);

    long countByRecipientUserIdAndIsReadFalse(String recipientUserId);

    boolean existsByRecipientUserIdAndTypeAndRelatedIssueIdAndMessageAndCreatedAtAfter(String recipientUserId, String type, String relatedIssueId, String message, java.time.Instant createdAt);

    List<Notification> findByRecipientUserIdAndIsReadFalse(String recipientUserId);

    void deleteByRecipientUserId(String recipientUserId);
}
