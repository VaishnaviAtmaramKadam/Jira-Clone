package com.example.jira.service;

import com.example.jira.dto.CollaboratorPresence;
import com.example.jira.dto.ProjectPresenceSnapshot;
import com.example.jira.model.Project;
import com.example.jira.model.ProjectPresenceLease;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class WebSocketSubscriptionRegistry {

    static final long PRESENCE_LEASE_MILLIS = 45_000;
    static final long PRESENCE_HEARTBEAT_MIN_INTERVAL_MILLIS = 5_000;

    private static final Logger logger = LoggerFactory.getLogger(WebSocketSubscriptionRegistry.class);

    private final UserRepository userRepository;
    private final Projectrepository projectRepository;
    private final ProjectPresenceStore presenceStore;
    private final WebSocketBroadcastService broadcastService;
    private final ConcurrentMap<String, SessionSubscriptions> sessions = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ProjectPresenceSnapshot> publishedSnapshots = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Object> projectSnapshotLocks = new ConcurrentHashMap<>();

    public WebSocketSubscriptionRegistry(
            UserRepository userRepository,
            Projectrepository projectRepository,
            ProjectPresenceStore presenceStore,
            @org.springframework.context.annotation.Lazy WebSocketBroadcastService broadcastService) {
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.presenceStore = presenceStore;
        this.broadcastService = broadcastService;
    }

    public void trackProjectSubscription(
            String sessionId,
            String subscriptionId,
            String userId,
            long expiresAtMillis,
            String projectId) {
        trackProjectSubscription(sessionId, subscriptionId, userId, expiresAtMillis, projectId, false);
    }

    public void trackProjectSubscription(
            String sessionId,
            String subscriptionId,
            String userId,
            long expiresAtMillis,
            String projectId,
            boolean presenceSubscription) {
        if (isBlank(sessionId) || isBlank(subscriptionId) || !ObjectId.isValid(userId)
                || !ObjectId.isValid(projectId)) {
            return;
        }

        boolean[] registered = {false};
        sessions.compute(sessionId, (key, current) -> {
            if (current != null && !current.userId.equalsIgnoreCase(userId)) {
                return current;
            }
            SessionSubscriptions session = current == null
                    ? new SessionSubscriptions(userId, expiresAtMillis)
                    : current;
            session.subscriptions.put(subscriptionId, new ProjectSubscription(projectId, presenceSubscription));
            registered[0] = true;
            return session;
        });
        if (!registered[0] || !presenceSubscription) {
            return;
        }
        try {
            presenceStore.register(sessionId, subscriptionId, userId, projectId,
                    Instant.ofEpochMilli(expiresAtMillis), Instant.now());
        } catch (RuntimeException exception) {
            sessions.computeIfPresent(sessionId, (key, session) -> {
                session.subscriptions.remove(subscriptionId);
                return session.isEmpty() ? null : session;
            });
            logger.error("Failed to register shared presence lease for project {}", projectId, exception);
            throw new MessageDeliveryException("Project presence registration is unavailable");
        }
    }

    public void removeSubscription(String sessionId, String subscriptionId) {
        if (isBlank(sessionId) || isBlank(subscriptionId)) {
            return;
        }
        List<ProjectSubscription> removedPresence = new ArrayList<>();
        sessions.computeIfPresent(sessionId, (key, session) -> {
            ProjectSubscription removed = session.subscriptions.remove(subscriptionId);
            if (removed != null && removed.presenceSubscription()) {
                removedPresence.add(removed);
            }
            return session.isEmpty() ? null : session;
        });
        Instant now = Instant.now();
        for (ProjectSubscription removed : removedPresence) {
            presenceStore.deactivateSubscription(sessionId, subscriptionId, removed.projectId(), now);
            broadcastPresenceSnapshot(removed.projectId());
        }
    }

    public void disconnect(String sessionId) {
        if (isBlank(sessionId)) {
            return;
        }
        SessionSubscriptions disconnected = sessions.remove(sessionId);
        if (disconnected == null) {
            return;
        }
        presenceStore.deactivateSession(sessionId, Instant.now());
        for (String projectId : disconnected.projectIdsWithPresence()) {
            broadcastPresenceSnapshot(projectId);
        }
    }

    @EventListener
    public void onSessionDisconnect(SessionDisconnectEvent event) {
        disconnect(event.getSessionId());
    }

    public void revokeProjectAccess(String userId, String projectId) {
        if (isBlank(userId) || isBlank(projectId)) {
            return;
        }
        presenceStore.deactivateUserProject(userId, projectId, Instant.now());
        removeProjectSubscriptions(userId, projectId);
        broadcastService.sendProjectAccessRevoked(userId, projectId);
        broadcastPresenceSnapshot(projectId);
    }

    public void revokeProject(String projectId) {
        if (isBlank(projectId)) {
            return;
        }
        presenceStore.deactivateProject(projectId, Instant.now());
        Set<String> userIds = new HashSet<>();
        for (SessionSubscriptions session : sessions.values()) {
            if (session.hasProject(projectId)) {
                userIds.add(session.userId);
            }
        }
        for (String userId : userIds) {
            removeProjectSubscriptions(userId, projectId);
            broadcastService.sendProjectAccessRevoked(userId, projectId);
        }
        broadcastPresenceSnapshot(projectId);
    }

    @Scheduled(fixedDelay = 5000)
    public void revalidateProjectSubscriptions() {
        revalidateProjectSubscriptions(System.currentTimeMillis());
    }

    void revalidateProjectSubscriptions(long nowMillis) {
        Set<UserProject> invalidAccess = new HashSet<>();
        Set<String> expiredSessions = new HashSet<>();
        Set<String> presenceChanged = new HashSet<>();
        Map<String, User> usersById = new java.util.HashMap<>();
        Set<String> loadedUserIds = new HashSet<>();
        Map<UserProject, Boolean> accessByUserProject = new java.util.HashMap<>();
        for (Map.Entry<String, SessionSubscriptions> entry : sessions.entrySet()) {
            String userId = entry.getValue().userId;
            List<String> projectIds = entry.getValue().projectIds();
            if (projectIds.isEmpty()) {
                continue;
            }

            try {
                if (nowMillis >= entry.getValue().expiresAtMillis) {
                    expiredSessions.add(entry.getKey());
                    continue;
                }
                User user;
                if (loadedUserIds.add(userId)) {
                    user = ObjectId.isValid(userId)
                            ? userRepository.findById(new ObjectId(userId)).orElse(null)
                            : null;
                    if (user != null) {
                        usersById.put(userId, user);
                    }
                } else {
                    user = usersById.get(userId);
                }
                if (user == null || !user.isActive()) {
                    for (String projectId : projectIds) {
                        invalidAccess.add(new UserProject(userId, projectId));
                    }
                    continue;
                }

                for (String projectId : projectIds) {
                    UserProject access = new UserProject(userId, projectId);
                    Boolean allowed = accessByUserProject.get(access);
                    if (allowed == null) {
                        allowed = hasCurrentProjectAccess(user, projectId);
                        accessByUserProject.put(access, allowed);
                    }
                    if (!allowed) {
                        invalidAccess.add(new UserProject(userId, projectId));
                    }
                }
            } catch (RuntimeException exception) {
                logger.error("WebSocket access revalidation failed for user {}; revoking tracked project subscriptions",
                        userId, exception);
                for (String projectId : projectIds) {
                    invalidAccess.add(new UserProject(userId, projectId));
                }
            }
        }

        for (String sessionId : expiredSessions) {
            SessionSubscriptions expired = sessions.remove(sessionId);
            if (expired != null) {
                presenceStore.deactivateSession(sessionId, Instant.ofEpochMilli(nowMillis));
                presenceChanged.addAll(expired.projectIdsWithPresence());
            }
        }
        for (UserProject access : invalidAccess) {
            presenceStore.deactivateUserProject(
                    access.userId(), access.projectId(), Instant.ofEpochMilli(nowMillis));
            if (removeProjectSubscriptions(access.userId(), access.projectId())) {
                broadcastService.sendProjectAccessRevoked(access.userId(), access.projectId());
                presenceChanged.add(access.projectId());
            }
        }
        for (String projectId : presenceChanged) {
            broadcastPresenceSnapshot(projectId, nowMillis);
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void refreshSharedPresence() {
        refreshSharedPresence(Instant.now());
    }

    void refreshSharedPresence(Instant now) {
        Set<String> localProjectIds = new HashSet<>();
        for (SessionSubscriptions session : sessions.values()) {
            localProjectIds.addAll(session.projectIdsWithPresence());
        }
        if (localProjectIds.isEmpty()) {
            return;
        }

        try {
            presenceStore.expire(now);
            presenceStore.cleanup(MongoProjectPresenceStore.retentionCutoff(now));
        } catch (RuntimeException exception) {
            logger.error("Shared WebSocket presence lease cleanup failed", exception);
        }

        for (String projectId : localProjectIds) {
            broadcastPresenceSnapshot(projectId, now.toEpochMilli());
        }
    }

    public void renewPresence(String sessionId, String userId, String projectId) {
        renewPresence(sessionId, userId, projectId, System.currentTimeMillis());
    }

    void renewPresence(String sessionId, String userId, String projectId, long nowMillis) {
        if (isBlank(sessionId) || !ObjectId.isValid(userId) || !ObjectId.isValid(projectId)) {
            throw new MessageDeliveryException("Forbidden presence heartbeat");
        }

        SessionSubscriptions session = sessions.get(sessionId);
        if (session == null || !session.userId.equalsIgnoreCase(userId)
                || !session.hasPresenceSubscription(projectId)
                || nowMillis >= session.expiresAtMillis) {
            throw new MessageDeliveryException("Forbidden presence heartbeat");
        }

        boolean[] accepted = {false};
        sessions.computeIfPresent(sessionId, (key, current) -> {
            long previousHeartbeat = current.lastHeartbeatAtMillis;
            if (current.userId.equalsIgnoreCase(userId)
                    && current.hasPresenceSubscription(projectId)
                    && nowMillis < current.expiresAtMillis
                    && (previousHeartbeat == Long.MIN_VALUE
                    || (nowMillis > previousHeartbeat
                    && nowMillis - previousHeartbeat >= PRESENCE_HEARTBEAT_MIN_INTERVAL_MILLIS))) {
                current.lastHeartbeatAtMillis = nowMillis;
                accepted[0] = true;
            }
            return current;
        });
        if (!accepted[0]) {
            throw new MessageDeliveryException("Presence heartbeat is too frequent or session is no longer active");
        }

        try {
            User user = userRepository.findById(new ObjectId(userId)).orElse(null);
            if (user == null || !user.isActive() || !hasCurrentProjectAccess(user, projectId)) {
                revokeProjectAccess(userId, projectId);
                throw new MessageDeliveryException("Project access revoked");
            }

            Instant heartbeatAt = Instant.ofEpochMilli(nowMillis);
            Instant tokenExpiry = Instant.ofEpochMilli(session.expiresAtMillis);
            Instant leaseExpiry = heartbeatAt.plusMillis(PRESENCE_LEASE_MILLIS);
            if (leaseExpiry.isAfter(tokenExpiry)) {
                leaseExpiry = tokenExpiry;
            }
            if (!presenceStore.renew(sessionId, userId, projectId, heartbeatAt, leaseExpiry)) {
                throw new MessageDeliveryException("Presence session is no longer active");
            }
            broadcastPresenceSnapshot(projectId, nowMillis);
        } catch (MessageDeliveryException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            logger.error("Project presence heartbeat validation failed for user {}", userId, exception);
            throw new MessageDeliveryException("Presence authorization could not be verified");
        }
    }

    private boolean hasCurrentProjectAccess(User user, String projectId) {
        if (!ObjectId.isValid(projectId)) {
            return false;
        }
        Project project = projectRepository.findById(new ObjectId(projectId)).orElse(null);
        return hasCurrentProjectAccess(user, project);
    }

    private boolean hasCurrentProjectAccess(User user, Project project) {
        if (project == null) {
            return false;
        }
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            return true;
        }
        return matchesIdentity(project.getOwnerId(), user)
                || (project.getMemberIds() != null
                && project.getMemberIds().stream().anyMatch(member -> matchesIdentity(member, user)));
    }

    private void broadcastPresenceSnapshot(String projectId) {
        broadcastPresenceSnapshot(projectId, System.currentTimeMillis());
    }

    private void broadcastPresenceSnapshot(String projectId, long nowMillis) {
        Object lock = projectSnapshotLocks.computeIfAbsent(projectId, ignored -> new Object());
        synchronized (lock) {
            Map<String, CollaboratorPresence> collaborators = new TreeMap<>();
            Instant now = Instant.ofEpochMilli(nowMillis);
            try {
                List<ProjectPresenceLease> activeLeases = presenceStore.findActive(projectId, now);
                Project project = activeLeases.isEmpty() || !ObjectId.isValid(projectId)
                        ? null
                        : projectRepository.findById(new ObjectId(projectId)).orElse(null);
                for (ProjectPresenceLease lease : activeLeases) {
                    if (collaborators.containsKey(lease.getUserId())) {
                        continue;
                    }
                    User user = ObjectId.isValid(lease.getUserId())
                            ? userRepository.findById(new ObjectId(lease.getUserId())).orElse(null)
                            : null;
                    if (user == null || !user.isActive() || !hasCurrentProjectAccess(user, project)) {
                        presenceStore.deactivateUserProject(lease.getUserId(), projectId, now);
                        continue;
                    }
                    collaborators.put(lease.getUserId(), new CollaboratorPresence(
                            lease.getUserId(), user.getName() == null ? "" : user.getName()));
                }
            } catch (RuntimeException exception) {
                logger.error("Failed to build shared project presence snapshot for project {}", projectId, exception);
                collaborators.clear();
            }
            ProjectPresenceSnapshot snapshot = new ProjectPresenceSnapshot(
                    "PRESENCE_SNAPSHOT", projectId, List.copyOf(collaborators.values()));
            if (!snapshot.equals(publishedSnapshots.get(projectId))) {
                if (broadcastService.broadcastPresenceSnapshot(snapshot)) {
                    publishedSnapshots.put(projectId, snapshot);
                }
            }
        }
    }

    private boolean matchesIdentity(String identity, User user) {
        if (identity == null || identity.isBlank()) {
            return false;
        }
        return identity.equalsIgnoreCase(user.getId())
                || (user.getEmail() != null && identity.equalsIgnoreCase(user.getEmail().trim()));
    }

    private boolean removeProjectSubscriptions(String userId, String projectId) {
        boolean removedAny = false;
        for (Map.Entry<String, SessionSubscriptions> entry : sessions.entrySet()) {
            SessionSubscriptions session = entry.getValue();
            if (!session.userId.equalsIgnoreCase(userId)) {
                continue;
            }
            boolean[] removed = {false};
            sessions.computeIfPresent(entry.getKey(), (key, current) -> {
                removed[0] = current.removeProject(projectId);
                return current.isEmpty() ? null : current;
            });
            removedAny |= removed[0];
        }
        return removedAny;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record UserProject(String userId, String projectId) { }
    private record ProjectSubscription(String projectId, boolean presenceSubscription) { }

    private static final class SessionSubscriptions {
        private final String userId;
        private final long expiresAtMillis;
        private final ConcurrentMap<String, ProjectSubscription> subscriptions = new ConcurrentHashMap<>();
        private volatile long lastHeartbeatAtMillis = Long.MIN_VALUE;

        private SessionSubscriptions(String userId, long expiresAtMillis) {
            this.userId = userId;
            this.expiresAtMillis = expiresAtMillis;
        }

        private List<String> projectIds() {
            return new ArrayList<>(new HashSet<>(subscriptions.values().stream()
                    .map(ProjectSubscription::projectId).toList()));
        }

        private boolean hasProject(String projectId) {
            return subscriptions.values().stream()
                    .anyMatch(subscription -> subscription.projectId().equals(projectId));
        }

        private boolean hasPresenceSubscription(String projectId) {
            return subscriptions.values().stream()
                    .anyMatch(subscription -> subscription.presenceSubscription()
                            && subscription.projectId().equals(projectId));
        }

        private Set<String> projectIdsWithPresence() {
            return new HashSet<>(subscriptions.values().stream()
                    .filter(ProjectSubscription::presenceSubscription)
                    .map(ProjectSubscription::projectId)
                    .toList());
        }

        private boolean removeProject(String projectId) {
            boolean removed = subscriptions.entrySet()
                    .removeIf(subscription -> subscription.getValue().projectId().equals(projectId));
            return removed;
        }

        private boolean isEmpty() {
            return subscriptions.isEmpty();
        }
    }
}
