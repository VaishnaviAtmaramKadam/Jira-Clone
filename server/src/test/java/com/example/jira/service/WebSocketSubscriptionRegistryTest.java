package com.example.jira.service;

import com.example.jira.dto.ProjectPresenceSnapshot;
import com.example.jira.model.Project;
import com.example.jira.model.ProjectPresenceLease;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.MessageDeliveryException;

import java.util.List;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketSubscriptionRegistryTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private Projectrepository projectRepository;

    @Mock
    private WebSocketBroadcastService broadcastService;

    private InMemoryProjectPresenceStore presenceStore;
    private WebSocketSubscriptionRegistry registry;

    @BeforeEach
    void setUp() {
        presenceStore = new InMemoryProjectPresenceStore();
        registry = new WebSocketSubscriptionRegistry(
                userRepository, projectRepository, presenceStore, broadcastService);
        lenient().when(broadcastService.broadcastPresenceSnapshot(any())).thenReturn(true);
    }

    @Test
    void revalidationRevokesAllTabsAfterMembershipRemovalAndNotifiesOnce() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        User user = activeUser(userId, "MEMBER");
        Project project = project(projectId, List.of());
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        registry.trackProjectSubscription("tab-one", "sub-one", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());
        registry.trackProjectSubscription("tab-two", "sub-two", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());

        registry.revalidateProjectSubscriptions();
        registry.revalidateProjectSubscriptions();

        verify(broadcastService, times(1))
                .sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void revalidationUsesCurrentRoleAndRevokesDemotedAdministratorWithoutMembership() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project(projectId, List.of())));
        registry.trackProjectSubscription("admin-session", "project-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());

        registry.revalidateProjectSubscriptions();

        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void revalidationRevokesAdministratorWhenProjectHasBeenDeleted() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "ADMIN")));
        when(projectRepository.findById(projectId)).thenReturn(Optional.empty());
        registry.trackProjectSubscription("admin-session", "project-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());

        registry.revalidateProjectSubscriptions();

        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void revalidationRevokesInactiveAndDeletedUsers() {
        ObjectId inactiveId = new ObjectId();
        ObjectId deletedId = new ObjectId();
        ObjectId projectId = new ObjectId();
        User inactive = activeUser(inactiveId, "MEMBER");
        inactive.setActive(false);
        when(userRepository.findById(inactiveId)).thenReturn(Optional.of(inactive));
        when(userRepository.findById(deletedId)).thenReturn(Optional.empty());
        registry.trackProjectSubscription("inactive-session", "sub-inactive", inactiveId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());
        registry.trackProjectSubscription("deleted-session", "sub-deleted", deletedId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());

        registry.revalidateProjectSubscriptions();

        verify(broadcastService).sendProjectAccessRevoked(inactiveId.toHexString(), projectId.toHexString());
        verify(broadcastService).sendProjectAccessRevoked(deletedId.toHexString(), projectId.toHexString());
        verifyNoInteractions(projectRepository);
    }

    @Test
    void expiredSessionIsInvalidatedWithoutRevokingOtherSessionsForSameUser() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        registry.trackProjectSubscription("expired-session", "expired-sub", userId.toHexString(),
                System.currentTimeMillis() - 1, projectId.toHexString());
        registry.trackProjectSubscription("disconnected-session", "disconnected-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());
        registry.disconnect("disconnected-session");

        registry.revalidateProjectSubscriptions();

        verifyNoInteractions(broadcastService);
        verifyNoInteractions(userRepository, projectRepository);
    }

    @Test
    void unsubscribingOneProjectDoesNotClearAnotherProjectInSameSession() {
        ObjectId userId = new ObjectId();
        ObjectId removedProjectId = new ObjectId();
        ObjectId retainedProjectId = new ObjectId();
        User user = activeUser(userId, "MEMBER");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(projectRepository.findById(retainedProjectId))
                .thenReturn(Optional.of(project(retainedProjectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("shared-session", "removed-sub", userId.toHexString(),
                Long.MAX_VALUE, removedProjectId.toHexString());
        registry.trackProjectSubscription("shared-session", "retained-sub", userId.toHexString(),
                Long.MAX_VALUE, retainedProjectId.toHexString());
        registry.removeSubscription("shared-session", "removed-sub");

        registry.revalidateProjectSubscriptions();

        verifyNoInteractions(broadcastService);
        verify(projectRepository).findById(retainedProjectId);
        verify(projectRepository, never()).findById(removedProjectId);
    }

    @Test
    void immediateProjectRevocationRemovesSubscriptionsForEverySession() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        registry.trackProjectSubscription("tab-one", "sub-one", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());
        registry.trackProjectSubscription("tab-two", "sub-two", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());

        registry.revokeProjectAccess(userId.toHexString(), projectId.toHexString());
        registry.revalidateProjectSubscriptions();

        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
        verifyNoInteractions(userRepository, projectRepository);
    }

    @Test
    void projectDeletionRevokesAllTrackedUsersIncludingAdministrators() {
        ObjectId memberId = new ObjectId();
        ObjectId adminId = new ObjectId();
        ObjectId projectId = new ObjectId();
        registry.trackProjectSubscription("member-session", "member-sub", memberId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());
        registry.trackProjectSubscription("admin-session", "admin-sub", adminId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString());

        registry.revokeProject(projectId.toHexString());
        registry.revalidateProjectSubscriptions();

        verify(broadcastService).sendProjectAccessRevoked(memberId.toHexString(), projectId.toHexString());
        verify(broadcastService).sendProjectAccessRevoked(adminId.toHexString(), projectId.toHexString());
        verifyNoInteractions(userRepository, projectRepository);
    }

    @Test
    void authorizedHeartbeatPublishesOnlyMinimalProjectScopedPresence() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        User user = activeUser(userId, "MEMBER");
        user.setName("Alice Example");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("presence-session", "presence-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        registry.renewPresence("presence-session", userId.toHexString(), projectId.toHexString(), 10_000);

        ArgumentCaptor<ProjectPresenceSnapshot> snapshot =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService).broadcastPresenceSnapshot(snapshot.capture());
        assertEquals("PRESENCE_SNAPSHOT", snapshot.getValue().eventType());
        assertEquals(projectId.toHexString(), snapshot.getValue().projectId());
        assertEquals(1, snapshot.getValue().collaborators().size());
        assertEquals(userId.toHexString(), snapshot.getValue().collaborators().get(0).userId());
        assertEquals("Alice Example", snapshot.getValue().collaborators().get(0).displayName());
    }

    @Test
    void heartbeatWithoutCurrentProjectAccessIsRejectedAndRevokesPresence() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of())));
        registry.trackProjectSubscription("presence-session", "presence-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        assertThrows(MessageDeliveryException.class, () -> registry.renewPresence(
                "presence-session", userId.toHexString(), projectId.toHexString(), 10_000));

        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void heartbeatRenewsLeaseAndExpiredLeaseIsRemovedByRevalidation() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("presence-session", "presence-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        registry.renewPresence("presence-session", userId.toHexString(), projectId.toHexString(), 1_000);
        registry.renewPresence("presence-session", userId.toHexString(), projectId.toHexString(), 30_000);
        registry.revalidateProjectSubscriptions(46_000);
        registry.revalidateProjectSubscriptions(75_000);
        registry.refreshSharedPresence(Instant.ofEpochMilli(75_000));

        ArgumentCaptor<ProjectPresenceSnapshot> snapshot =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, times(2)).broadcastPresenceSnapshot(snapshot.capture());
        assertEquals(List.of(), snapshot.getAllValues().get(1).collaborators());
        verify(broadcastService, never())
                .sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void duplicateSubscriptionRegistrationProducesOnePresenceEntry() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("duplicate-session", "same-subscription", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        registry.trackProjectSubscription("duplicate-session", "same-subscription", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        registry.renewPresence("duplicate-session", userId.toHexString(), projectId.toHexString(),
                System.currentTimeMillis());

        ArgumentCaptor<ProjectPresenceSnapshot> snapshot =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService).broadcastPresenceSnapshot(snapshot.capture());
        assertEquals(1, snapshot.getValue().collaborators().size());
    }

    @Test
    void heartbeatRateLimitRejectsExcessTrafficBeforeDatabaseAccess() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("rate-limited-session", "presence-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        long nowMillis = System.currentTimeMillis();
        registry.renewPresence("rate-limited-session", userId.toHexString(), projectId.toHexString(), nowMillis);
        assertThrows(MessageDeliveryException.class, () -> registry.renewPresence(
                "rate-limited-session", userId.toHexString(), projectId.toHexString(), nowMillis + 1_000));

        verify(userRepository, times(2)).findById(userId);
        verify(projectRepository, times(2)).findById(projectId);
        verify(broadcastService, times(1)).broadcastPresenceSnapshot(any(ProjectPresenceSnapshot.class));
    }

    @Test
    void multipleTabsRemainOnlineUntilTheLastSessionDisconnectsAndAreDeduplicated() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        User user = activeUser(userId, "MEMBER");
        user.setName("Collaborator");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("tab-one", "presence-one", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        registry.trackProjectSubscription("tab-two", "presence-two", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        long nowMillis = System.currentTimeMillis();
        registry.renewPresence("tab-one", userId.toHexString(), projectId.toHexString(), nowMillis);
        registry.renewPresence("tab-two", userId.toHexString(), projectId.toHexString(), nowMillis);
        registry.disconnect("tab-one");
        verify(broadcastService, times(1)).broadcastPresenceSnapshot(any(ProjectPresenceSnapshot.class));

        registry.disconnect("tab-two");

        ArgumentCaptor<ProjectPresenceSnapshot> snapshots =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, times(2)).broadcastPresenceSnapshot(snapshots.capture());
        assertEquals(1, snapshots.getAllValues().get(0).collaborators().size());
        assertEquals(List.of(), snapshots.getAllValues().get(1).collaborators());
    }

    @Test
    void revokingProjectAccessRemovesUserFromPresenceSnapshot() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        User user = activeUser(userId, "MEMBER");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("presence-session", "presence-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        registry.renewPresence("presence-session", userId.toHexString(), projectId.toHexString(),
                System.currentTimeMillis());

        registry.revokeProjectAccess(userId.toHexString(), projectId.toHexString());

        ArgumentCaptor<ProjectPresenceSnapshot> snapshots =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, times(2)).broadcastPresenceSnapshot(snapshots.capture());
        assertEquals(List.of(), snapshots.getAllValues().get(1).collaborators());
    }

    @Test
    void sessionsOnTwoInstancesShareLeasesAndInstancePollingPublishesRemotePresence() {
        ObjectId firstUserId = new ObjectId();
        ObjectId secondUserId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(firstUserId))
                .thenReturn(Optional.of(activeUser(firstUserId, "MEMBER")));
        when(userRepository.findById(secondUserId))
                .thenReturn(Optional.of(activeUser(secondUserId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(
                        firstUserId.toHexString(), secondUserId.toHexString()))));

        WebSocketSubscriptionRegistry instanceOne = registry;
        WebSocketSubscriptionRegistry instanceTwo = new WebSocketSubscriptionRegistry(
                userRepository, projectRepository, presenceStore, broadcastService);
        long now = System.currentTimeMillis();
        instanceOne.trackProjectSubscription("node-one-tab", "presence-one", firstUserId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        instanceOne.renewPresence("node-one-tab", firstUserId.toHexString(), projectId.toHexString(), now);
        instanceTwo.trackProjectSubscription("node-two-tab", "presence-two", secondUserId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);

        instanceTwo.refreshSharedPresence();

        ArgumentCaptor<ProjectPresenceSnapshot> snapshot =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, atLeastOnce()).broadcastPresenceSnapshot(snapshot.capture());
        ProjectPresenceSnapshot remoteSnapshot = snapshot.getAllValues().get(snapshot.getAllValues().size() - 1);
        assertEquals(1, remoteSnapshot.collaborators().size());
        assertEquals(firstUserId.toHexString(), remoteSnapshot.collaborators().get(0).userId());

        instanceTwo.renewPresence("node-two-tab", secondUserId.toHexString(),
                projectId.toHexString(), now + 15_000);
        instanceOne.refreshSharedPresence();
        verify(broadcastService, atLeastOnce()).broadcastPresenceSnapshot(any(ProjectPresenceSnapshot.class));
    }

    @Test
    void sameUserSessionsAcrossInstancesAggregateIntoOneCollaborator() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        WebSocketSubscriptionRegistry instanceTwo = new WebSocketSubscriptionRegistry(
                userRepository, projectRepository, presenceStore, broadcastService);
        long now = System.currentTimeMillis();
        registry.trackProjectSubscription("node-one-tab", "presence-one", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        instanceTwo.trackProjectSubscription("node-two-tab", "presence-two", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        registry.renewPresence("node-one-tab", userId.toHexString(), projectId.toHexString(), now);
        instanceTwo.renewPresence("node-two-tab", userId.toHexString(), projectId.toHexString(), now);

        assertEquals(2, presenceStore.findActive(projectId.toHexString(), Instant.ofEpochMilli(now)).size());
        ArgumentCaptor<ProjectPresenceSnapshot> snapshots =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, atLeastOnce()).broadcastPresenceSnapshot(snapshots.capture());
        assertEquals(1, snapshots.getAllValues().get(snapshots.getAllValues().size() - 1)
                .collaborators().size());
    }

    @Test
    void disconnectingOneSharedSessionDoesNotRemoveAnotherUsersOrTabsLease() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        User user = activeUser(userId, "MEMBER");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("tab-one", "presence-one", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        registry.trackProjectSubscription("tab-two", "presence-two", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        long now = System.currentTimeMillis();
        registry.renewPresence("tab-one", userId.toHexString(), projectId.toHexString(), now);
        registry.renewPresence("tab-two", userId.toHexString(), projectId.toHexString(), now);

        registry.disconnect("tab-one");

        assertEquals(1, presenceStore.findActive(projectId.toHexString(), Instant.ofEpochMilli(now)).size());
        registry.refreshSharedPresence();
        ArgumentCaptor<ProjectPresenceSnapshot> snapshot =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, atLeastOnce()).broadcastPresenceSnapshot(snapshot.capture());
        assertEquals(1, snapshot.getAllValues().get(snapshot.getAllValues().size() - 1)
                .collaborators().size());
    }

    @Test
    void concurrentDisconnectsCleanOnlyTheirOwnLeases() throws InterruptedException {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("parallel-tab-one", "presence-one", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        registry.trackProjectSubscription("parallel-tab-two", "presence-two", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        long now = System.currentTimeMillis();
        registry.renewPresence("parallel-tab-one", userId.toHexString(), projectId.toHexString(), now);
        registry.renewPresence("parallel-tab-two", userId.toHexString(), projectId.toHexString(), now);

        CountDownLatch start = new CountDownLatch(1);
        Thread first = new Thread(() -> awaitThenDisconnect(start, "parallel-tab-one"));
        Thread second = new Thread(() -> awaitThenDisconnect(start, "parallel-tab-two"));
        first.start();
        second.start();
        start.countDown();
        first.join();
        second.join();

        assertTrue(presenceStore.findActive(
                projectId.toHexString(), Instant.ofEpochMilli(System.currentTimeMillis())).isEmpty());
        registry.refreshSharedPresence();
        ArgumentCaptor<ProjectPresenceSnapshot> snapshots =
                ArgumentCaptor.forClass(ProjectPresenceSnapshot.class);
        verify(broadcastService, atLeastOnce()).broadcastPresenceSnapshot(snapshots.capture());
        assertEquals(List.of(), snapshots.getAllValues().get(snapshots.getAllValues().size() - 1)
                .collaborators());
    }

    @Test
    void failedSnapshotBroadcastIsRetriedOnTheNextSharedPresencePoll() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser(userId, "MEMBER")));
        when(projectRepository.findById(projectId))
                .thenReturn(Optional.of(project(projectId, List.of(userId.toHexString()))));
        registry.trackProjectSubscription("retry-session", "presence-sub", userId.toHexString(),
                Long.MAX_VALUE, projectId.toHexString(), true);
        when(broadcastService.broadcastPresenceSnapshot(any())).thenReturn(false, true);

        long now = System.currentTimeMillis();
        registry.renewPresence("retry-session", userId.toHexString(), projectId.toHexString(), now);
        registry.refreshSharedPresence(Instant.ofEpochMilli(now + 1_000));

        verify(broadcastService, times(2)).broadcastPresenceSnapshot(any(ProjectPresenceSnapshot.class));
    }

    private User activeUser(ObjectId id, String role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        user.setEmail("user@example.com");
        user.setName("Test User");
        return user;
    }

    private Project project(ObjectId id, List<String> members) {
        Project project = new Project();
        project.setId(id);
        project.setOwnerId(new ObjectId().toHexString());
        project.setMemberIds(members);
        return project;
    }

    private void awaitThenDisconnect(CountDownLatch start, String sessionId) {
        try {
            start.await();
            registry.disconnect(sessionId);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrent disconnect test interrupted", exception);
        }
    }

    private static final class InMemoryProjectPresenceStore implements ProjectPresenceStore {
        private final Map<String, ProjectPresenceLease> leases = new ConcurrentHashMap<>();

        @Override
        public synchronized void register(
                String sessionId, String subscriptionId, String userId, String projectId,
                Instant tokenExpiresAt, Instant now) {
            String id = key(sessionId, subscriptionId, projectId);
            ProjectPresenceLease lease = leases.computeIfAbsent(id, ignored -> new ProjectPresenceLease());
            lease.setId(id);
            lease.setSessionKey(MongoProjectPresenceStore.hash(sessionId));
            lease.setSubscriptionKey(MongoProjectPresenceStore.hash(subscriptionId));
            lease.setUserId(userId);
            lease.setProjectId(projectId);
            lease.setTokenExpiresAt(tokenExpiresAt);
            lease.setExpiresAt(Instant.EPOCH);
            lease.setUpdatedAt(now);
            lease.setActive(true);
        }

        @Override
        public synchronized boolean renew(String sessionId, String userId, String projectId,
                                          Instant now, Instant leaseExpiresAt) {
            boolean renewed = false;
            for (ProjectPresenceLease lease : leases.values()) {
                if (lease.isActive() && lease.getSessionKey().equals(MongoProjectPresenceStore.hash(sessionId))
                        && lease.getUserId().equals(userId) && lease.getProjectId().equals(projectId)
                        && lease.getTokenExpiresAt().isAfter(now)) {
                    lease.setExpiresAt(leaseExpiresAt);
                    lease.setUpdatedAt(now);
                    renewed = true;
                }
            }
            return renewed;
        }

        @Override
        public synchronized void deactivateSubscription(
                String sessionId, String subscriptionId, String projectId, Instant now) {
            deactivate(key(sessionId, subscriptionId, projectId), now);
        }

        @Override
        public synchronized void deactivateSession(String sessionId, Instant now) {
            String sessionKey = MongoProjectPresenceStore.hash(sessionId);
            leases.values().stream().filter(lease -> lease.getSessionKey().equals(sessionKey))
                    .forEach(lease -> deactivate(lease, now));
        }

        @Override
        public synchronized void deactivateUserProject(String userId, String projectId, Instant now) {
            leases.values().stream().filter(lease -> lease.getUserId().equals(userId)
                            && lease.getProjectId().equals(projectId))
                    .forEach(lease -> deactivate(lease, now));
        }

        @Override
        public synchronized void deactivateProject(String projectId, Instant now) {
            leases.values().stream().filter(lease -> lease.getProjectId().equals(projectId))
                    .forEach(lease -> deactivate(lease, now));
        }

        @Override
        public synchronized List<ProjectPresenceLease> findActive(String projectId, Instant now) {
            List<ProjectPresenceLease> results = new ArrayList<>();
            for (ProjectPresenceLease lease : leases.values()) {
                if (lease.isActive() && lease.getProjectId().equals(projectId)
                        && lease.getExpiresAt().isAfter(now) && lease.getTokenExpiresAt().isAfter(now)) {
                    results.add(lease);
                }
            }
            return results;
        }

        @Override
        public synchronized void expire(Instant now) {
            leases.values().stream().filter(lease -> lease.isActive()
                            && lease.getExpiresAt().isAfter(Instant.EPOCH)
                            && (!lease.getExpiresAt().isAfter(now) || !lease.getTokenExpiresAt().isAfter(now)))
                    .forEach(lease -> deactivate(lease, now));
        }

        @Override
        public synchronized void cleanup(Instant olderThan) {
            leases.entrySet().removeIf(entry -> !entry.getValue().isActive()
                    && entry.getValue().getUpdatedAt().isBefore(olderThan));
        }

        private void deactivate(String id, Instant now) {
            ProjectPresenceLease lease = leases.get(id);
            if (lease != null) {
                deactivate(lease, now);
            }
        }

        private void deactivate(ProjectPresenceLease lease, Instant now) {
            lease.setActive(false);
            lease.setExpiresAt(now);
            lease.setUpdatedAt(now);
        }

        private String key(String sessionId, String subscriptionId, String projectId) {
            String sessionKey = MongoProjectPresenceStore.hash(sessionId);
            String subscriptionKey = MongoProjectPresenceStore.hash(subscriptionId);
            return MongoProjectPresenceStore.hash(sessionKey + ":" + subscriptionKey + ":" + projectId);
        }
    }
}
