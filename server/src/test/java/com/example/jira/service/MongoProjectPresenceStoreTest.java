package com.example.jira.service;

import com.mongodb.client.result.UpdateResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MongoProjectPresenceStoreTest {

    private MongoTemplate mongoTemplate;
    private MongoProjectPresenceStore store;

    @BeforeEach
    void setUp() {
        mongoTemplate = mock(MongoTemplate.class);
        var indexOperations = mock(org.springframework.data.mongodb.core.index.IndexOperations.class);
        when(mongoTemplate.indexOps(com.example.jira.model.ProjectPresenceLease.class))
                .thenReturn(indexOperations);
        store = new MongoProjectPresenceStore(mongoTemplate);
    }

    @Test
    void registrationUsesDeterministicOpaqueSessionAndSubscriptionKeys() {
        String sessionId = "raw-stomp-session-id";
        String subscriptionId = "raw-subscription-id";
        Instant now = Instant.parse("2026-11-21T00:00:00Z");
        store.register(sessionId, subscriptionId, "user-1", "project-1",
                now.plusSeconds(3600), now);

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).upsert(query.capture(), update.capture(), eq(
                com.example.jira.model.ProjectPresenceLease.class));
        String serializedQuery = query.getValue().getQueryObject().toString();
        assertFalse(serializedQuery.contains(sessionId));
        assertFalse(serializedQuery.contains(subscriptionId));
        assertTrue(serializedQuery.contains(MongoProjectPresenceStore.hash(
                MongoProjectPresenceStore.hash(sessionId) + ":"
                + MongoProjectPresenceStore.hash(subscriptionId) + ":project-1")));
        assertTrue(update.getValue().getUpdateObject().toString().contains("active"));
    }

    @Test
    void heartbeatRenewalRequiresTheMatchingActiveSessionAndCurrentToken() {
        when(mongoTemplate.updateMulti(any(Query.class), any(Update.class), any(Class.class)))
                .thenReturn(UpdateResult.acknowledged(1L, 1L, null));
        Instant now = Instant.parse("2026-11-21T00:00:00Z");

        assertTrue(store.renew("raw-session", "user-1", "project-1",
                now, now.plusSeconds(45)));

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).updateMulti(query.capture(), any(Update.class), any(Class.class));
        String serializedQuery = query.getValue().getQueryObject().toString();
        assertTrue(serializedQuery.contains(MongoProjectPresenceStore.hash("raw-session")));
        assertTrue(serializedQuery.contains("user-1"));
        assertTrue(serializedQuery.contains("project-1"));
        assertTrue(serializedQuery.contains("tokenExpiresAt"));
        assertTrue(serializedQuery.contains("active"));
    }

    @Test
    void disconnectDeactivatesOnlyRecordsForItsOpaqueSessionKey() {
        store.deactivateSession("raw-session", Instant.parse("2026-11-21T00:00:00Z"));

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).updateMulti(query.capture(), update.capture(), any(Class.class));
        String serializedQuery = query.getValue().getQueryObject().toString();
        assertTrue(serializedQuery.contains(MongoProjectPresenceStore.hash("raw-session")));
        assertFalse(serializedQuery.contains("raw-session"));
        assertTrue(update.getValue().getUpdateObject().toString().contains("active"));
    }

    @Test
    void sharedSnapshotQueryIncludesOnlyLiveLeases() {
        store.findActive("project-1", Instant.parse("2026-11-21T00:00:00Z"));

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(query.capture(), eq(com.example.jira.model.ProjectPresenceLease.class));
        String serializedQuery = query.getValue().getQueryObject().toString();
        assertTrue(serializedQuery.contains("active"));
        assertTrue(serializedQuery.contains("expiresAt"));
        assertTrue(serializedQuery.contains("tokenExpiresAt"));
        assertTrue(serializedQuery.contains("project-1"));
    }

    @Test
    void indexInitializationCreatesQueriesNeededForSharedLeaseOperations() {
        var indexOperations = mock(org.springframework.data.mongodb.core.index.IndexOperations.class);
        when(mongoTemplate.indexOps(com.example.jira.model.ProjectPresenceLease.class))
                .thenReturn(indexOperations);

        store.ensureIndexes();

        verify(indexOperations, times(4)).createIndex(any());
    }
}
