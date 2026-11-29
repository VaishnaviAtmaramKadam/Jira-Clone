package com.example.jira.service;

import com.example.jira.dto.TimeLogRequest;
import com.example.jira.model.Issue;
import com.example.jira.model.Notification;
import com.example.jira.model.Project;
import com.example.jira.model.TimeLog;
import com.example.jira.model.TimeLogAudit;
import com.example.jira.model.User;
import com.example.jira.model.WebSocketOutboxEvent;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.TimeLogAuditRepository;
import com.example.jira.repository.UserRepository;
import com.mongodb.client.MongoClient;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.aop.support.AopUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Import(TimeLogMongoTransactionIntegrationTest.FailureInjectionConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TimeLogMongoTransactionIntegrationTest {

    private static final String DATABASE_NAME =
            "jira_task2_transaction_test_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private IssueService issueService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private IssueRepository issueRepository;

    @Autowired
    private Projectrepository projectRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TimeLogAuditRepository timeLogAuditRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MongoClient mongoClient;

    @Autowired
    private WebSocketOutboxStore outboxStore;

    @Autowired
    private FailureAfterIssueWrite failureAfterIssueWrite;

    @DynamicPropertySource
    static void useDedicatedLocalDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri",
                () -> "mongodb://127.0.0.1:27017/" + DATABASE_NAME + "?replicaSet=rs0");
    }

    @BeforeEach
    void prepareIsolatedCollectionsAndVerifyReplicaSet() {
        assertTrue(DATABASE_NAME.startsWith("jira_task2_transaction_test_"));
        if (!mongoTemplate.collectionExists("issues")) {
            mongoTemplate.createCollection("issues");
        }
        if (!mongoTemplate.collectionExists("timelog_audits")) {
            mongoTemplate.createCollection("timelog_audits");
        }
        outboxStore.initializeIndexes();
        mongoTemplate.remove(new Query(), WebSocketOutboxEvent.class);
        mongoTemplate.remove(new Query(), Notification.class);

        Document hello = mongoTemplate.executeCommand(new Document("hello", 1));
        assertNotNull(hello);
        assertEquals("rs0", hello.getString("setName"));
        assertEquals(Boolean.TRUE, hello.getBoolean("isWritablePrimary"));
    }

    @AfterAll
    void dropOnlyThisTestDatabase() {
        if (!DATABASE_NAME.startsWith("jira_task2_transaction_test_")) {
            throw new IllegalStateException("Refusing to drop a database outside the isolated test namespace");
        }
        mongoClient.getDatabase(DATABASE_NAME).drop();
    }

    @Test
    void editFailureAfterIssueWriteRollsBackIssueAndAudit() {
        Fixture fixture = createFixture();
        failureAfterIssueWrite.failOnceFor(fixture.issueId);

        assertThrows(InjectedWriteFailure.class, () -> issueService.updateTimeLog(
                fixture.issueId.toHexString(),
                fixture.log.getId(),
                new TimeLogRequest(null, null, 45, "Edited work", null, LocalDate.now().minusDays(1).toString()),
                fixture.actorId.toHexString()));

        assertTrue(failureAfterIssueWrite.sawActiveTransaction());
        Issue storedIssue = issueRepository.findById(fixture.issueId).orElseThrow();
        TimeLog storedLog = storedIssue.getTimeLogs().get(0);
        assertEquals(30, storedLog.getTimeSpentMinutes());
        assertEquals("Original work", storedLog.getDescription());
        assertEquals(fixture.originalWorkDate, storedLog.getWorkDate());
        assertEquals(30, storedIssue.getTimeSpentMinutes());
        assertEquals(210, storedIssue.getRemainingEstimateMinutes());
        assertTrue(timeLogAuditRepository.findByTimeLogIdOrderByTimestampDesc(fixture.log.getId()).isEmpty());
        assertTrue(mongoTemplate.findAll(WebSocketOutboxEvent.class).isEmpty());
    }

    @Test
    void deleteFailureAfterIssueWriteRollsBackIssueAndAudit() {
        Fixture fixture = createFixture();
        failureAfterIssueWrite.failOnceFor(fixture.issueId);

        assertThrows(InjectedWriteFailure.class, () -> issueService.deleteTimeLog(
                fixture.issueId.toHexString(), fixture.log.getId(), fixture.actorId.toHexString()));

        assertTrue(failureAfterIssueWrite.sawActiveTransaction());
        Issue storedIssue = issueRepository.findById(fixture.issueId).orElseThrow();
        assertEquals(1, storedIssue.getTimeLogs().size());
        assertEquals(fixture.log.getId(), storedIssue.getTimeLogs().get(0).getId());
        assertEquals(30, storedIssue.getTimeSpentMinutes());
        assertEquals(210, storedIssue.getRemainingEstimateMinutes());
        assertTrue(timeLogAuditRepository.findByTimeLogIdOrderByTimestampDesc(fixture.log.getId()).isEmpty());
        assertTrue(mongoTemplate.findAll(WebSocketOutboxEvent.class).isEmpty());
    }

    @Test
    void committedWorkLogMutationPersistsItsOutboxEvent() {
        Fixture fixture = createFixture();

        issueService.addTimeLog(
                fixture.issueId.toHexString(),
                new TimeLogRequest(null, null, 15, "Committed work", null, LocalDate.now().toString()),
                fixture.actorId.toHexString());

        assertTrue(mongoTemplate.findAll(WebSocketOutboxEvent.class).stream()
                .anyMatch(event -> "ISSUE_UPDATED".equals(event.getEventType())
                        && event.getPayloadJson().contains(fixture.issueId.toHexString())));
    }

    @Test
    void notificationAndItsRealtimeOutboxRecordCommitTogether() {
        String recipientId = new ObjectId().toHexString();

        Notification notification = notificationService.notify(
                recipientId, null, "ISSUE_ASSIGNED", "Assigned to a task",
                new ObjectId().toHexString(), new ObjectId().toHexString());

        assertNotNull(notification);
        WebSocketOutboxEvent outboxEvent = mongoTemplate.findAll(WebSocketOutboxEvent.class).stream()
                .filter(event -> "NOTIFICATION".equals(event.getDestinationType()))
                .findFirst()
                .orElseThrow();
        assertEquals(recipientId, outboxEvent.getRecipientUserId());
        assertTrue(outboxEvent.getPayloadJson().contains(notification.getId()));
        assertFalse(outboxEvent.getPayloadJson().toLowerCase().contains("password"));
        assertFalse(outboxEvent.getPayloadJson().toLowerCase().contains("token"));
    }

    @Test
    void workLogMutationsHaveTransactionalBoundaries() throws NoSuchMethodException {
        assertTrue(AopUtils.isAopProxy(issueService));
        assertTrue(IssueService.class
                .getMethod("updateTimeLog", String.class, String.class, TimeLogRequest.class, String.class)
                .isAnnotationPresent(Transactional.class));
        assertTrue(IssueService.class
                .getMethod("deleteTimeLog", String.class, String.class, String.class)
                .isAnnotationPresent(Transactional.class));
    }

    private Fixture createFixture() {
        ObjectId actorId = new ObjectId();
        ObjectId projectId = new ObjectId();
        ObjectId issueId = new ObjectId();
        String workDate = LocalDate.now().minusDays(2).toString();

        User actor = new User();
        actor.setId(actorId);
        actor.setName("Transaction Test Actor");
        actor.setEmail(actorId + "@example.invalid");
        actor.setRole("MEMBER");
        userRepository.save(actor);

        Project project = new Project();
        project.setId(projectId);
        project.setName("Transaction Test Project");
        project.setKey("TX" + actorId.toHexString().substring(0, 5).toUpperCase());
        project.setOwnerId(actorId.toHexString());
        project.setMemberIds(List.of(actorId.toHexString()));
        projectRepository.save(project);

        TimeLog log = new TimeLog(actorId.toHexString(), actor.getName(), 30, "Original work", workDate);
        log.setEstimateSequence(1);
        log.setRemainingEstimateMode(TimeLog.RemainingEstimateMode.AUTO);

        Issue issue = new Issue();
        issue.setId(issueId);
        issue.setTitle("Transaction rollback fixture");
        issue.setType("TASK");
        issue.setProjectId(projectId.toHexString());
        issue.setAssigneeId(actorId.toHexString());
        issue.setOriginalEstimateMinutes(240);
        issue.setRemainingEstimateMinutes(210);
        issue.setTimeSpentMinutes(30);
        issue.setTimeLogSequence(1);
        issue.setRemainingEstimateBaselineSequence(0);
        issue.setRemainingEstimateBaselineMinutes(240);
        issue.setTimeLogs(new ArrayList<>(List.of(log)));
        issueRepository.save(issue);

        return new Fixture(actorId, issueId, log, workDate);
    }

    private record Fixture(ObjectId actorId, ObjectId issueId, TimeLog log, String originalWorkDate) {}

    @TestConfiguration
    static class FailureInjectionConfiguration {
        @Bean
        FailureAfterIssueWrite failureAfterIssueWrite() {
            return new FailureAfterIssueWrite();
        }

        @Bean
        @Primary
        IssueRepository issueRepositoryWithPostWriteFailure(
                @Qualifier("issueRepository") IssueRepository delegate,
                FailureAfterIssueWrite failureAfterIssueWrite) {
            return (IssueRepository) Proxy.newProxyInstance(
                    IssueRepository.class.getClassLoader(),
                    new Class<?>[] { IssueRepository.class },
                    (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(delegate, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                        if ("save".equals(method.getName())
                                && args != null
                                && args.length > 0
                                && args[0] instanceof Issue issue) {
                            failureAfterIssueWrite.failAfterSuccessfulWrite(issue);
                        }
                        return result;
                    });
        }
    }

    static class FailureAfterIssueWrite {
        private final AtomicReference<ObjectId> issueIdToFail = new AtomicReference<>();
        private final AtomicBoolean sawActiveTransaction = new AtomicBoolean();

        void failOnceFor(ObjectId issueId) {
            sawActiveTransaction.set(false);
            issueIdToFail.set(issueId);
        }

        void failAfterSuccessfulWrite(Issue issue) {
            ObjectId expectedIssueId = issueIdToFail.get();
            if (expectedIssueId != null
                    && expectedIssueId.equals(issue.getObjectId())
                    && issueIdToFail.compareAndSet(expectedIssueId, null)) {
                sawActiveTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
                throw new InjectedWriteFailure();
            }
        }

        boolean sawActiveTransaction() {
            return sawActiveTransaction.get();
        }
    }

    static class InjectedWriteFailure extends RuntimeException {}
}
