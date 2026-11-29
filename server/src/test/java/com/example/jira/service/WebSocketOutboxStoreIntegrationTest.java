package com.example.jira.service;

import com.example.jira.model.Issue;
import com.example.jira.model.WebSocketOutboxEvent;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

class WebSocketOutboxStoreIntegrationTest {

    private static final String DATABASE_NAME =
            "jira_task4_outbox_test_" + UUID.randomUUID().toString().replace("-", "");

    private static MongoClient mongoClient;
    private static MongoTemplate mongoTemplate;
    private static WebSocketOutboxStore store;
    private static WebSocketOutboxService outboxService;
    private static TransactionTemplate transactions;

    @org.junit.jupiter.api.BeforeAll
    static void connectToIsolatedReplicaSetDatabase() {
        mongoClient = MongoClients.create(
                "mongodb://127.0.0.1:27017/" + DATABASE_NAME + "?replicaSet=rs0");
        var factory = new SimpleMongoClientDatabaseFactory(mongoClient, DATABASE_NAME);
        mongoTemplate = new MongoTemplate(factory);
        store = new WebSocketOutboxStore(mongoTemplate);
        store.initializeIndexes();
        outboxService = new WebSocketOutboxService(store);
        transactions = new TransactionTemplate(new MongoTransactionManager(factory));
    }

    @BeforeEach
    void clearOnlyIsolatedOutboxCollection() {
        mongoTemplate.remove(new Query(), WebSocketOutboxEvent.class);
    }

    @AfterAll
    static void dropOnlyIsolatedOutboxTestDatabase() {
        if (mongoClient == null) {
            return;
        }
        try {
            if (!DATABASE_NAME.startsWith("jira_task4_outbox_test_")) {
                throw new IllegalStateException("Refusing to drop a database outside the isolated test namespace");
            }
            mongoClient.getDatabase(DATABASE_NAME).drop();
        } finally {
            mongoClient.close();
        }
    }

    @Test
    void outboxInsertCommitsAndRollsBackWithMutationTransaction() {
        Issue issue = issueSnapshot("committed-issue");
        transactions.executeWithoutResult(status ->
                outboxService.recordIssueEvent("ISSUE_UPDATED", issue.getProjectId(), issue));

        List<WebSocketOutboxEvent> committed = mongoTemplate.findAll(WebSocketOutboxEvent.class);
        assertEquals(1, committed.size());
        assertEquals("PENDING", committed.get(0).getStatus());
        assertTrue(committed.get(0).getPayloadJson().contains("committed-issue"));

        mongoTemplate.remove(new Query(), WebSocketOutboxEvent.class);
        transactions.executeWithoutResult(status -> {
            Issue rolledBackIssue = issueSnapshot("rolled-back-issue");
            outboxService.recordIssueEvent("ISSUE_UPDATED", rolledBackIssue.getProjectId(), rolledBackIssue);
            status.setRollbackOnly();
        });

        assertTrue(mongoTemplate.findAll(WebSocketOutboxEvent.class).isEmpty());
    }

    @Test
    void outboxRejectsWritesOutsideAMutationTransaction() {
        Issue issue = issueSnapshot("no-transaction");
        assertThrows(IllegalStateException.class, () ->
                outboxService.recordIssueEvent("ISSUE_UPDATED", issue.getProjectId(), issue));
    }

    @Test
    void workerClaimIsExclusiveAndExpiredClaimsAreRecoverableAfterRestart() throws Exception {
        store.enqueue(event("first"));
        Instant now = Instant.now().plusSeconds(1);
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> {
                await(start);
                return store.claimNext(now, "node-a");
            });
            var second = executor.submit(() -> {
                await(start);
                return store.claimNext(now, "node-b");
            });
            start.countDown();
            WebSocketOutboxEvent claimA = first.get(5, TimeUnit.SECONDS);
            WebSocketOutboxEvent claimB = second.get(5, TimeUnit.SECONDS);
            assertEquals(1, java.util.stream.Stream.of(claimA, claimB)
                    .filter(java.util.Objects::nonNull).count());

            WebSocketOutboxEvent claimed = claimA != null ? claimA : claimB;
            WebSocketOutboxEvent recovered = store.claimNext(
                    claimed.getLeaseUntil().plusMillis(1), "restarted-node");
            assertNotNull(recovered);
            assertEquals(claimed.getEventId(), recovered.getEventId());
            assertEquals(2, recovered.getAttempts());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void failedPublicationBackoffKeepsLaterSameAggregateQueued() {
        Instant now = Instant.now();
        store.enqueue(event("first"));
        store.enqueue(event("second"));
        store.enqueue(event("other-project", "PROJECT:other-project"));

        WebSocketOutboxEvent first = store.claimNext(now.plusSeconds(5), "worker");
        assertEquals("first", first.getEventType());
        assertTrue(store.recordFailure(first, "worker", now.plusSeconds(5), "PUBLISH_FAILED"));
        WebSocketOutboxEvent otherProject = store.claimNext(now.plusSeconds(5), "other-worker");
        assertEquals("other-project", otherProject.getEventType());
        assertTrue(store.markPublished(otherProject.getObjectId(), "other-worker", now.plusSeconds(5)));

        WebSocketOutboxEvent retried = store.claimNext(now.plusSeconds(6), "worker");
        assertEquals(first.getEventId(), retried.getEventId());
        assertEquals(2, retried.getAttempts());
        assertTrue(store.markPublished(retried.getObjectId(), "worker", now.plusSeconds(6)));

        WebSocketOutboxEvent second = store.claimNext(now.plusSeconds(6).plusMillis(1), "worker");
        assertEquals("second", second.getEventType());
    }

    @Test
    void readyEventsAreClaimedInCreationOrder() {
        store.enqueue(event("first"));
        store.enqueue(event("second"));
        Instant now = Instant.now().plusSeconds(1);

        WebSocketOutboxEvent first = store.claimNext(now, "worker");
        assertEquals("first", first.getEventType());
        assertTrue(store.markPublished(first.getObjectId(), "worker", now));

        WebSocketOutboxEvent second = store.claimNext(now.plusMillis(1), "worker");
        assertEquals("second", second.getEventType());
    }

    @Test
    void retriesBecomeDeadLettersAndProcessedRecordsHaveRetention() {
        store.enqueue(event("retry"));
        Instant now = Instant.now().plusSeconds(1);
        WebSocketOutboxEvent event = null;
        for (int attempt = 1; attempt <= WebSocketOutboxStore.MAX_ATTEMPTS; attempt++) {
            event = store.claimNext(now, "worker");
            assertNotNull(event);
            assertEquals(attempt, event.getAttempts());
            assertTrue(store.recordFailure(event, "worker", now, "PUBLISH_FAILED"));
            now = now.plusSeconds(600);
        }

        assertEquals("DEAD", mongoTemplate.findAll(WebSocketOutboxEvent.class).get(0).getStatus());
        assertEquals(0, store.cleanup(now.plus(java.time.Duration.ofDays(29))));
        assertEquals(1, store.cleanup(now.plus(java.time.Duration.ofDays(31))));

        store.enqueue(event("published"));
        WebSocketOutboxEvent published = store.claimNext(now.plusSeconds(1), "worker");
        assertNotNull(published);
        assertTrue(store.markPublished(published.getObjectId(), "worker", now.plusSeconds(1)));
        assertEquals(1, store.cleanup(now.plusSeconds(1).plus(java.time.Duration.ofDays(8))));
    }

    @Test
    void outboxPayloadContainsOnlyExpectedIssueSynchronizationData() {
        Issue issue = issueSnapshot("safe-issue");
        issue.setDescription("issue body");
        transactions.executeWithoutResult(status ->
                outboxService.recordIssueEvent("ISSUE_UPDATED", issue.getProjectId(), issue));
        String payload = mongoTemplate.findAll(WebSocketOutboxEvent.class).get(0).getPayloadJson();
        assertTrue(payload.contains("issue body"));
        assertTrue(payload.contains("\"createdAt\":\""));
        assertFalse(payload.toLowerCase().contains("password"));
        assertFalse(payload.toLowerCase().contains("token"));
    }

    private static WebSocketOutboxEvent event(String eventType) {
        return event(eventType, "PROJECT:project-id");
    }

    private static WebSocketOutboxEvent event(String eventType, String aggregateKey) {
        WebSocketOutboxEvent event = new WebSocketOutboxEvent();
        event.setEventId(UUID.randomUUID().toString());
        event.setDestinationType("ISSUE");
        event.setEventType(eventType);
        event.setAggregateKey(aggregateKey);
        event.setProjectId("project-id");
        event.setPayloadJson("{\"id\":\"safe-issue\"}");
        event.setStatus("PENDING");
        event.setAttempts(0);
        event.setCreatedAt(Instant.now());
        event.setNextAttemptAt(Instant.now());
        return event;
    }

    private static Issue issueSnapshot(String id) {
        Issue issue = new Issue();
        issue.setId(new org.bson.types.ObjectId());
        issue.setTitle(id);
        issue.setProjectId("project-id");
        return issue;
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for concurrent claim test", e);
        }
    }
}
