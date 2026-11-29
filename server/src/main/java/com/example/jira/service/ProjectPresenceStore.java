package com.example.jira.service;

import com.example.jira.model.ProjectPresenceLease;

import java.time.Instant;
import java.util.List;

public interface ProjectPresenceStore {

    void register(String sessionId, String subscriptionId, String userId, String projectId,
                  Instant tokenExpiresAt, Instant now);

    boolean renew(String sessionId, String userId, String projectId, Instant now, Instant leaseExpiresAt);

    void deactivateSubscription(String sessionId, String subscriptionId, String projectId, Instant now);

    void deactivateSession(String sessionId, Instant now);

    void deactivateUserProject(String userId, String projectId, Instant now);

    void deactivateProject(String projectId, Instant now);

    List<ProjectPresenceLease> findActive(String projectId, Instant now);

    void expire(Instant now);

    void cleanup(Instant olderThan);
}
