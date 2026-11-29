package com.example.jira.service;

import com.example.jira.model.ProjectPresenceLease;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MongoProjectPresenceStoreIntegrationTest {

    private static final String DATABASE_NAME =
            "jira_task4_presence_test_" + UUID.randomUUID().toString().replace("-", "");

    private static MongoClient mongoClient;
    private static MongoTemplate mongoTemplate;
    private static MongoProjectPresenceStore store;

    @BeforeAll
    static void connectToIsolatedReplicaSetDatabase() {
        mongoClient = MongoClients.create(
                "mongodb://127.0.0.1:27017/" + DATABASE_NAME + "?replicaSet=rs0");
        mongoTemplate = new MongoTemplate(
                new SimpleMongoClientDatabaseFactory(mongoClient, DATABASE_NAME));
        store = new MongoProjectPresenceStore(mongoTemplate);
    }

    @AfterAll
    static void dropOnlyIsolatedPresenceTestDatabase() {
        if (mongoClient == null) {
            return;
        }
        try {
            if (!DATABASE_NAME.startsWith("jira_task4_presence_test_")) {
                throw new IllegalStateException("Refusing to drop a database outside the isolated test namespace");
            }
            mongoClient.getDatabase(DATABASE_NAME).drop();
        } finally {
            mongoClient.close();
        }
    }

    @Test
    void sessionsShareLeasesAndDisconnectOnlyDeactivatesItsOwnTab() {
        String projectId = "project-id";
        String userId = "user-id";
        String nodeOneSession = "node-one-session";
        String nodeTwoSession = "node-two-session";
        Instant now = Instant.now();
        Instant tokenExpiry = now.plusSeconds(3600);

        store.register(nodeOneSession, "subscription-one", userId, projectId, tokenExpiry, now);
        store.register(nodeTwoSession, "subscription-two", userId, projectId, tokenExpiry, now);
        assertTrue(store.renew(nodeOneSession, userId, projectId, now, now.plusSeconds(45)));
        assertTrue(store.renew(nodeTwoSession, userId, projectId, now, now.plusSeconds(45)));

        List<ProjectPresenceLease> online = store.findActive(projectId, now);
        assertEquals(2, online.size());
        assertEquals(Set.of(
                        MongoProjectPresenceStore.hash(nodeOneSession),
                        MongoProjectPresenceStore.hash(nodeTwoSession)),
                online.stream().map(ProjectPresenceLease::getSessionKey).collect(java.util.stream.Collectors.toSet()));
        assertTrue(online.stream().noneMatch(lease -> lease.getSessionKey().equals(nodeOneSession)
                || lease.getSessionKey().equals(nodeTwoSession)));

        store.deactivateSession(nodeOneSession, now.plusMillis(1));

        List<ProjectPresenceLease> remaining = store.findActive(projectId, now.plusMillis(1));
        assertEquals(1, remaining.size());
        assertEquals(MongoProjectPresenceStore.hash(nodeTwoSession), remaining.get(0).getSessionKey());
    }

    @Test
    void expiredAndRevokedLeasesAreExcludedAndCleanedIdempotently() {
        String projectId = "project-expiry";
        String userId = "user-expiry";
        String firstSession = "expiry-session-one";
        String secondSession = "expiry-session-two";
        Instant now = Instant.now();
        Instant tokenExpiry = now.plusSeconds(3600);

        store.register(firstSession, "sub-one", userId, projectId, tokenExpiry, now);
        store.register(secondSession, "sub-two", userId, projectId, tokenExpiry, now);
        store.renew(firstSession, userId, projectId, now, now.plusSeconds(45));
        store.renew(secondSession, userId, projectId, now, now.plusSeconds(45));
        store.deactivateUserProject(userId, projectId, now.plusSeconds(1));
        store.deactivateUserProject(userId, projectId, now.plusSeconds(1));

        assertTrue(store.findActive(projectId, now.plusSeconds(1)).isEmpty());
        store.expire(now.plusSeconds(60));
        store.cleanup(now.plusSeconds(86_401));
        assertEquals(0, mongoTemplate.count(
                Query.query(org.springframework.data.mongodb.core.query.Criteria.where("projectId").is(projectId)),
                ProjectPresenceLease.class));
    }

    @Test
    void aHeartbeatCannotResurrectAnAtomicallyDeactivatedLease() {
        String projectId = "project-race";
        String userId = "user-race";
        String sessionId = "race-session";
        Instant now = Instant.now();
        store.register(sessionId, "race-sub", userId, projectId, now.plusSeconds(600), now);

        store.deactivateSession(sessionId, now.plusMillis(1));

        assertFalse(store.renew(sessionId, userId, projectId,
                now.plusMillis(2), now.plusSeconds(45)));
        assertTrue(store.findActive(projectId, now.plusMillis(2)).isEmpty());
    }
}
