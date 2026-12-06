package com.example.jira.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.bson.types.ObjectId;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.jira.dto.TimeLogRequest;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.TimeLog;
import com.example.jira.model.User;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.TimeLogAuditRepository;
import com.example.jira.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class IssueServiceTest {

    @Mock
    private IssueRepository issueRepository;

    @Mock
    private Projectrepository projectRepository;

    @Mock
    private TimeLogAuditRepository timeLogAuditRepository;

    @Mock
    private WebSocketBroadcastService broadcastService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private IssueService issueService;

    private ObjectId parentId;
    private ObjectId subtaskId;
    private ObjectId depId;
    private Issue parentIssue;
    private Issue dependencyIssue;

    @BeforeEach
    void setUp() {
        parentId = new ObjectId();
        subtaskId = new ObjectId();
        depId = new ObjectId();

        parentIssue = new Issue();
        parentIssue.setId(parentId);
        parentIssue.setTitle("Parent Task");
        parentIssue.setType("TASK");
        parentIssue.setStatus("TODO");
        parentIssue.setProjectId("proj-1");
        parentIssue.setAssigneeId("user-1");

        dependencyIssue = new Issue();
        dependencyIssue.setId(depId);
        dependencyIssue.setTitle("Dependency Task");
        dependencyIssue.setType("TASK");
        dependencyIssue.setStatus("TODO");
        dependencyIssue.setProjectId("proj-1");
    }

    @Test
    void testCreateRegularIssue_Success() {
        Issue issue = new Issue();
        issue.setTitle("New Task");
        issue.setType("TASK");
        issue.setProjectId("proj-1");

        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue created = issueService.createIssue(issue);
        assertNotNull(created);
        assertEquals("New Task", created.getTitle());
        assertEquals("TODO", created.getStatus());
        assertTrue(created.getDependencyIssueIds().isEmpty());
    }

    @Test
    void testCreateIssue_MissingTitle_Throws() {
        Issue issue = new Issue();
        issue.setTitle("");
        assertThrows(IllegalArgumentException.class, () -> issueService.createIssue(issue));
    }

    @Test
    void testCreateIssue_CannotInjectEmbeddedWorkLogs() {
        Issue issue = new Issue();
        issue.setTitle("New Task");
        issue.setType("TASK");
        issue.setTimeSpentMinutes(120);
        issue.setTimeLogs(List.of(new TimeLog("attacker", "Attacker", 120, "Injected")));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue created = issueService.createIssue(issue);

        assertEquals(0, created.getTimeSpentMinutes());
        assertTrue(created.getTimeLogs().isEmpty());
    }

    @Test
    void testCreateIssue_DoesNotReuseClientSuppliedId() {
        Issue issue = new Issue();
        issue.setId(new ObjectId());
        issue.setTitle("New Task");
        issue.setType("TASK");
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue created = issueService.createIssue(issue);

        assertNull(created.getObjectId());
    }

    @Test
    void testUpdateIssue_IgnoresEmbeddedWorkLogChanges() {
        TimeLog existingLog = new TimeLog("user-1", "John", 60, "Existing");
        parentIssue.setTimeLogs(List.of(existingLog));
        parentIssue.setTimeSpentMinutes(60);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setTimeSpentMinutes(900);
        update.setTimeLogs(List.of(new TimeLog("attacker", "Attacker", 900, "Injected")));

        Issue result = issueService.updateIssue(parentId.toHexString(), update);

        assertEquals(60, result.getTimeSpentMinutes());
        assertEquals(1, result.getTimeLogs().size());
        assertEquals(existingLog.getId(), result.getTimeLogs().get(0).getId());
    }

    @Test
    void testCreateSubtask_WithoutParent_Throws() {
        Issue subtask = new Issue();
        subtask.setTitle("Subtask");
        subtask.setType("SUBTASK");

        assertThrows(IllegalArgumentException.class, () -> issueService.createIssue(subtask));
    }

    @Test
    void testCreateSubtask_WithValidParent_Success() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue subtask = new Issue();
        subtask.setTitle("Subtask 1");
        subtask.setType("SUBTASK");
        subtask.setParentIssueId(parentId.toHexString());

        Issue created = issueService.createIssue(subtask);
        assertNotNull(created);
        assertEquals("proj-1", created.getProjectId());
        assertEquals(parentId.toHexString(), created.getParentIssueId());
    }

    @Test
    void testCreateSubtask_ParentIsSubtask_Throws() {
        parentIssue.setType("SUBTASK");
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        Issue subtask = new Issue();
        subtask.setTitle("Nested Subtask");
        subtask.setType("SUBTASK");
        subtask.setParentIssueId(parentId.toHexString());

        assertThrows(IllegalArgumentException.class, () -> issueService.createIssue(subtask));
    }

    @Test
    void testStatusChange_BlockedByIncompleteDependency_Throws() {
        Issue task = new Issue();
        task.setId(new ObjectId());
        task.setTitle("Blocked Task");
        task.setStatus("TODO");
        task.setProjectId("proj-1");
        task.setDependencyIssueIds(List.of(depId.toHexString()));

        when(issueRepository.findById(task.getObjectId())).thenReturn(Optional.of(task));
        when(issueRepository.findById(depId)).thenReturn(Optional.of(dependencyIssue));

        Issue update = new Issue();
        update.setStatus("IN_PROGRESS");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> issueService.updateIssue(task.getId(), update));
        assertTrue(ex.getMessage().contains("Cannot start this task"));
    }

    @Test
    void testStatusChange_AllowedWhenDependencyDone() {
        Issue task = new Issue();
        task.setId(new ObjectId());
        task.setTitle("Blocked Task");
        task.setStatus("TODO");
        task.setProjectId("proj-1");
        task.setDependencyIssueIds(List.of(depId.toHexString()));

        dependencyIssue.setStatus("DONE");

        when(issueRepository.findById(task.getObjectId())).thenReturn(Optional.of(task));
        when(issueRepository.findById(depId)).thenReturn(Optional.of(dependencyIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setStatus("IN_PROGRESS");

        Issue result = issueService.updateIssue(task.getId(), update);
        assertEquals("IN_PROGRESS", result.getStatus());
    }

    @Test
    void testParentCompletion_BlockedByIncompleteSubtasks_Throws() {
        Issue subtask = new Issue();
        subtask.setId(subtaskId);
        subtask.setTitle("Pending Subtask");
        subtask.setStatus("TODO");
        subtask.setParentIssueId(parentId.toHexString());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask));

        Issue update = new Issue();
        update.setStatus("DONE");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> issueService.updateIssue(parentId.toHexString(), update));
        assertTrue(ex.getMessage().contains("Incomplete subtasks"));
    }

    @Test
    void testParentCompletion_AllowedWhenSubtasksDone() {
        Issue subtask = new Issue();
        subtask.setId(subtaskId);
        subtask.setTitle("Done Subtask");
        subtask.setStatus("DONE");
        subtask.setParentIssueId(parentId.toHexString());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setStatus("DONE");

        Issue result = issueService.updateIssue(parentId.toHexString(), update);
        assertEquals("DONE", result.getStatus());
    }

    @Test
    void testUpdateDependencies_SelfDependency_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(IllegalArgumentException.class,
                () -> issueService.updateDependencies(parentId.toHexString(), List.of(parentId.toHexString())));
    }

    @Test
    void testUpdateDependencies_CircularDependency_Throws() {
        Issue issueA = new Issue();
        issueA.setId(parentId);
        issueA.setProjectId("proj-1");
        issueA.setDependencyIssueIds(new ArrayList<>(List.of(depId.toHexString())));

        dependencyIssue.setDependencyIssueIds(new ArrayList<>());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(issueA));
        when(issueRepository.findById(depId)).thenReturn(Optional.of(dependencyIssue));

        // Now trying to make B depend on A (when A already depends on B)
        assertThrows(IllegalArgumentException.class,
                () -> issueService.updateDependencies(depId.toHexString(), List.of(parentId.toHexString())));
    }

    @Test
    void testDeleteIssue_WithSubtasks_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        Issue subtask = new Issue();
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask));

        assertThrows(IllegalArgumentException.class,
                () -> issueService.deleteIssue(parentId.toHexString()));
    }

    @Test
    void testAddTimeLog_Success_AutoCalculatesSpentAndRemaining() {
        parentIssue.setOriginalEstimateMinutes(480);
        parentIssue.setRemainingEstimateMinutes(480);
        parentIssue.setTimeSpentMinutes(0);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TimeLogRequest request = new TimeLogRequest("user-1", "John", 120, "Design work", null);
        Issue updated = issueService.addTimeLog(parentId.toHexString(), request, "user-1");

        assertEquals(120, updated.getTimeSpentMinutes());
        assertEquals(360, updated.getRemainingEstimateMinutes());
        assertEquals(1, updated.getTimeLogs().size());
        assertEquals("Design work", updated.getTimeLogs().get(0).getDescription());
    }

    @Test
    void testAddTimeLog_BroadcastOccursAfterTransactionCommit() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();

        try {
            issueService.addTimeLog(
                    parentId.toHexString(), timeLogRequest(30, "AUTO", null), "user-1");
            verifyNoInteractions(broadcastService);

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(synchronization -> synchronization.afterCommit());

            verify(broadcastService).broadcastIssueUpdated(parentIssue);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void testTimeLogLifecycle_AutomaticReductionEditAndDelete() {
        parentIssue.setOriginalEstimateMinutes(240);
        parentIssue.setRemainingEstimateMinutes(240);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue added = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "AUTO", null), "user-1");
        TimeLog log = added.getTimeLogs().get(0);
        assertEquals(210, added.getRemainingEstimateMinutes());

        Issue edited = issueService.updateTimeLog(
                parentId.toHexString(), log.getId(), timeLogRequest(45, null, null), "user-1");
        assertEquals(195, edited.getRemainingEstimateMinutes());
        assertEquals(45, edited.getTimeSpentMinutes());

        Issue deleted = issueService.deleteTimeLog(parentId.toHexString(), log.getId(), "user-1");
        assertEquals(240, deleted.getRemainingEstimateMinutes());
        assertEquals(0, deleted.getTimeSpentMinutes());
    }

    @Test
    void testTimeLogLifecycle_LeaveEstimateUnchangedOnAddEditAndDelete() {
        parentIssue.setOriginalEstimateMinutes(240);
        parentIssue.setRemainingEstimateMinutes(240);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue added = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "LEAVE", 240), "user-1");
        TimeLog log = added.getTimeLogs().get(0);
        assertEquals(240, added.getRemainingEstimateMinutes());

        Issue edited = issueService.updateTimeLog(
                parentId.toHexString(), log.getId(), timeLogRequest(45, null, null), "user-1");
        assertEquals(240, edited.getRemainingEstimateMinutes());

        Issue deleted = issueService.deleteTimeLog(parentId.toHexString(), log.getId(), "user-1");
        assertEquals(240, deleted.getRemainingEstimateMinutes());
    }

    @Test
    void testTimeLogLifecycle_CustomEstimateSurvivesEditAndRecalculatesAfterDelete() {
        parentIssue.setOriginalEstimateMinutes(240);
        parentIssue.setRemainingEstimateMinutes(240);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue added = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "CUSTOM", 180), "user-1");
        TimeLog log = added.getTimeLogs().get(0);
        assertEquals(180, added.getRemainingEstimateMinutes());

        Issue edited = issueService.updateTimeLog(
                parentId.toHexString(), log.getId(), timeLogRequest(45, null, null), "user-1");
        assertEquals(180, edited.getRemainingEstimateMinutes());

        Issue deleted = issueService.deleteTimeLog(parentId.toHexString(), log.getId(), "user-1");
        assertEquals(240, deleted.getRemainingEstimateMinutes());
    }

    @Test
    void testTimeLogLifecycle_MultiplePoliciesReplayInCreationOrder() {
        parentIssue.setOriginalEstimateMinutes(120);
        parentIssue.setRemainingEstimateMinutes(120);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        issueService.addTimeLog(parentId.toHexString(), timeLogRequest(30, "AUTO", null), "user-1");
        TimeLog leaveLog = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(20, "LEAVE", 90), "user-1").getTimeLogs().get(1);
        issueService.addTimeLog(parentId.toHexString(), timeLogRequest(60, "AUTO", null), "user-1");
        TimeLog customLog = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(10, "CUSTOM", 50), "user-1").getTimeLogs().get(3);
        TimeLog lastLog = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(75, "AUTO", null), "user-1").getTimeLogs().get(4);
        assertEquals(0, parentIssue.getRemainingEstimateMinutes());

        Issue afterEdit = issueService.updateTimeLog(
                parentId.toHexString(), leaveLog.getId(), timeLogRequest(40, null, null), "user-1");
        assertEquals(0, afterEdit.getRemainingEstimateMinutes());

        Issue afterDelete = issueService.deleteTimeLog(parentId.toHexString(), lastLog.getId(), "user-1");
        assertEquals(50, afterDelete.getRemainingEstimateMinutes());

        Issue afterCustomDelete = issueService.deleteTimeLog(parentId.toHexString(), customLog.getId(), "user-1");
        assertEquals(30, afterCustomDelete.getRemainingEstimateMinutes());
    }

    @Test
    void testTimeLogLifecycle_ManualEstimateChangeCreatesNewBaseline() {
        parentIssue.setOriginalEstimateMinutes(240);
        parentIssue.setRemainingEstimateMinutes(240);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TimeLog oldLog = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "AUTO", null), "user-1").getTimeLogs().get(0);
        assertEquals(210, parentIssue.getRemainingEstimateMinutes());

        Issue manuallyEstimated = issueService.updateEstimate(parentId.toHexString(), 300, 180, "user-1");
        assertEquals(180, manuallyEstimated.getRemainingEstimateMinutes());

        Issue afterOldLogEdit = issueService.updateTimeLog(
                parentId.toHexString(), oldLog.getId(), timeLogRequest(45, null, null), "user-1");
        assertEquals(180, afterOldLogEdit.getRemainingEstimateMinutes());

        TimeLog newLog = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(20, "AUTO", null), "user-1").getTimeLogs().get(1);
        assertEquals(160, parentIssue.getRemainingEstimateMinutes());

        Issue afterNewLogEdit = issueService.updateTimeLog(
                parentId.toHexString(), newLog.getId(), timeLogRequest(40, null, null), "user-1");
        assertEquals(140, afterNewLogEdit.getRemainingEstimateMinutes());

        Issue afterNewLogDelete = issueService.deleteTimeLog(parentId.toHexString(), newLog.getId(), "user-1");
        assertEquals(180, afterNewLogDelete.getRemainingEstimateMinutes());

        Issue afterOldLogDelete = issueService.deleteTimeLog(parentId.toHexString(), oldLog.getId(), "user-1");
        assertEquals(180, afterOldLogDelete.getRemainingEstimateMinutes());
        assertTrue(afterOldLogDelete.getTimeLogs().isEmpty());
    }

    @Test
    void testTimeLogLifecycle_AutomaticReductionClampsAtZeroAndReversesOnEdit() {
        parentIssue.setOriginalEstimateMinutes(20);
        parentIssue.setRemainingEstimateMinutes(20);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TimeLog log = issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "AUTO", null), "user-1").getTimeLogs().get(0);
        assertEquals(0, parentIssue.getRemainingEstimateMinutes());

        issueService.updateTimeLog(
                parentId.toHexString(), log.getId(), timeLogRequest(10, null, null), "user-1");
        assertEquals(10, parentIssue.getRemainingEstimateMinutes());

        issueService.deleteTimeLog(parentId.toHexString(), log.getId(), "user-1");
        assertEquals(20, parentIssue.getRemainingEstimateMinutes());
    }

    private TimeLogRequest timeLogRequest(int minutes, String mode, Integer customRemainingMinutes) {
        return timeLogRequest(minutes, mode, customRemainingMinutes, "Work");
    }

    private TimeLogRequest timeLogRequest(
            int minutes,
            String mode,
            Integer customRemainingMinutes,
            String description) {
        TimeLogRequest request = new TimeLogRequest(
                "ignored", "ignored", minutes, description, customRemainingMinutes);
        request.setRemainingEstimateMode(mode);
        return request;
    }

    @Test
    void testAddTimeLog_ProjectManagerAllowedAndRequestIdentityIgnored() {
        ObjectId projectId = new ObjectId();
        ObjectId managerObjectId = new ObjectId();
        String managerId = managerObjectId.toHexString();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(managerId));
        User manager = new User();
        manager.setId(managerObjectId);
        manager.setName("Actual Manager");
        manager.setRole("ADMIN");
        parentIssue.setProjectId(projectId.toHexString());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(managerObjectId)).thenReturn(Optional.of(manager));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TimeLogRequest request = new TimeLogRequest("forged-user", "Forged Name", 30, "Review", null);
        Issue updated = issueService.addTimeLog(parentId.toHexString(), request, managerId);

        assertEquals(managerId, updated.getTimeLogs().get(0).getUserId());
        assertEquals("Actual Manager", updated.getTimeLogs().get(0).getUserName());
        verify(timeLogAuditRepository).save(any());
    }

    @Test
    void testAddTimeLog_ReporterOnlyDenied() {
        ObjectId projectId = new ObjectId();
        ObjectId reporterObjectId = new ObjectId();
        User reporter = new User();
        reporter.setId(reporterObjectId);
        Project project = new Project();
        project.setId(projectId);
        parentIssue.setProjectId(projectId.toHexString());
        parentIssue.setReporterId(reporterObjectId.toHexString());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(reporterObjectId)).thenReturn(Optional.of(reporter));

        assertThrows(SecurityException.class, () -> issueService.addTimeLog(
                parentId.toHexString(),
                new TimeLogRequest("ignored", "ignored", 30, "Review", null),
                reporterObjectId.toHexString()));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testAddTimeLog_DescriptionRequiredAndLengthLimited() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(IllegalArgumentException.class, () -> issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "AUTO", null, "  "), "user-1"));
        assertThrows(IllegalArgumentException.class, () -> issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "AUTO", null, "x".repeat(2001)), "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testAddTimeLog_RejectsDeletedAssigneeIdentity() {
        String deletedActorId = new ObjectId().toHexString();
        parentIssue.setAssigneeId(deletedActorId);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(SecurityException.class, () -> issueService.addTimeLog(
                parentId.toHexString(), timeLogRequest(30, "AUTO", null), deletedActorId));
        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testGetTimeLogs_RequiresProjectMembership() {
        ObjectId projectId = new ObjectId();
        ObjectId memberId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(memberId.toHexString()));
        User member = new User();
        member.setId(memberId);
        parentIssue.setProjectId(projectId.toHexString());
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(memberId)).thenReturn(Optional.of(member));

        assertTrue(issueService.getTimeLogs(parentId.toHexString(), memberId.toHexString()).isEmpty());
        assertThrows(SecurityException.class,
                () -> issueService.getTimeLogs(parentId.toHexString(), new ObjectId().toHexString()));
        assertThrows(SecurityException.class,
                () -> issueService.getTimeLogs(parentId.toHexString(), null));
    }

    @Test
    void testAddTimeLog_OrdinaryProjectMemberDenied() {
        ObjectId projectId = new ObjectId();
        ObjectId memberObjectId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(memberObjectId.toHexString()));
        User member = new User();
        member.setId(memberObjectId);
        member.setRole("MEMBER");
        parentIssue.setProjectId(projectId.toHexString());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(memberObjectId)).thenReturn(Optional.of(member));

        assertThrows(SecurityException.class, () -> issueService.addTimeLog(
                parentId.toHexString(),
                new TimeLogRequest("ignored", "ignored", 30, "Review", null),
                memberObjectId.toHexString()));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testDeleteTimeLog_AssigneeCannotDeleteAnotherUsersLog() {
        TimeLog log = new TimeLog("another-user", "Other", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(SecurityException.class,
                () -> issueService.deleteTimeLog(parentId.toHexString(), log.getId(), "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testAddTimeLog_ProjectOwnerWithoutAdminRoleDenied() {
        ObjectId projectId = new ObjectId();
        ObjectId ownerObjectId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setOwnerId(ownerObjectId.toHexString());
        User owner = new User();
        owner.setId(ownerObjectId);
        owner.setRole("MEMBER");
        parentIssue.setProjectId(projectId.toHexString());

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(ownerObjectId)).thenReturn(Optional.of(owner));

        assertThrows(SecurityException.class, () -> issueService.addTimeLog(
                parentId.toHexString(),
                new TimeLogRequest("ignored", "ignored", 30, "Review", null),
                ownerObjectId.toHexString()));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testAddTimeLog_ExplicitRemainingEstimate() {
        parentIssue.setOriginalEstimateMinutes(480);
        parentIssue.setRemainingEstimateMinutes(480);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TimeLogRequest request = new TimeLogRequest("user-1", "John", 120, "Coding", 200);
        Issue updated = issueService.addTimeLog(parentId.toHexString(), request, "user-1");

        assertEquals(120, updated.getTimeSpentMinutes());
        assertEquals(200, updated.getRemainingEstimateMinutes());
    }

    @Test
    void testAddTimeLog_InvalidTimeSpent_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        TimeLogRequest request = new TimeLogRequest("user-1", "John", 0, "Nothing", null);
        assertThrows(IllegalArgumentException.class,
                () -> issueService.addTimeLog(parentId.toHexString(), request, "user-1"));
    }

    @Test
    void testAddTimeLog_NegativeTimeSpent_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        TimeLogRequest request = new TimeLogRequest("user-1", "John", -1, "Invalid", null);

        assertThrows(IllegalArgumentException.class,
                () -> issueService.addTimeLog(parentId.toHexString(), request, "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testAddTimeLog_FutureWorkDate_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        TimeLogRequest request = new TimeLogRequest(
                "user-1", "John", 30, "Future", null, java.time.LocalDate.now().plusDays(1).toString());

        assertThrows(IllegalArgumentException.class,
                () -> issueService.addTimeLog(parentId.toHexString(), request, "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testAddTimeLog_MalformedWorkDate_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        TimeLogRequest request = new TimeLogRequest("user-1", "John", 30, "Invalid date", null, "2026-02-31");

        assertThrows(IllegalArgumentException.class,
                () -> issueService.addTimeLog(parentId.toHexString(), request, "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testUpdateTimeLog_SuccessUpdatesFieldsRecalculatesTotalAndAudits() {
        TimeLog editedLog = new TimeLog("user-1", "John", 90, "Old description", "2026-11-18");
        TimeLog otherLog = new TimeLog("other-user", "Other", 20, "Other work", "2026-11-17");
        parentIssue.setTimeLogs(new ArrayList<>(List.of(editedLog, otherLog)));
        parentIssue.setTimeSpentMinutes(999);
        parentIssue.setRemainingEstimateMinutes(200);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(timeLogAuditRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        TimeLogRequest request = new TimeLogRequest(
                "forged-user", "Forged Name", 45, "Updated description", null, "2026-11-16");
        Issue result = issueService.updateTimeLog(parentId.toHexString(), editedLog.getId(), request, "user-1");

        assertEquals(65, result.getTimeSpentMinutes());
        assertEquals(200, result.getRemainingEstimateMinutes());
        assertEquals(45, editedLog.getTimeSpentMinutes());
        assertEquals("Updated description", editedLog.getDescription());
        assertEquals("2026-11-16", editedLog.getWorkDate());
        assertEquals("user-1", editedLog.getUserId());
        assertEquals("John", editedLog.getUserName());

        ArgumentCaptor<com.example.jira.model.TimeLogAudit> auditCaptor =
                ArgumentCaptor.forClass(com.example.jira.model.TimeLogAudit.class);
        InOrder inOrder = inOrder(timeLogAuditRepository, issueRepository);
        inOrder.verify(timeLogAuditRepository).save(auditCaptor.capture());
        inOrder.verify(issueRepository).save(any(Issue.class));
        com.example.jira.model.TimeLogAudit audit = auditCaptor.getValue();
        assertEquals("UPDATE", audit.getAction());
        assertEquals("user-1", audit.getUserId());
        assertEquals(90, audit.getPreviousTimeSpentMinutes());
        assertEquals("Old description", audit.getPreviousDescription());
        assertEquals("2026-11-18", audit.getPreviousWorkDate());
        assertEquals(45, audit.getNewTimeSpentMinutes());
        assertEquals("Updated description", audit.getNewDescription());
        assertEquals("2026-11-16", audit.getNewWorkDate());
        assertEquals("AUTO", audit.getPreviousRemainingEstimateMode());
        assertEquals("AUTO", audit.getNewRemainingEstimateMode());
        assertNotNull(audit.getTimestamp());
    }

    @Test
    void testUpdateTimeLog_AuditPersistenceFailurePreventsIssueSave() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        doThrow(new IllegalStateException("audit persistence failed"))
                .when(timeLogAuditRepository).save(any());

        assertThrows(IllegalStateException.class, () -> issueService.updateTimeLog(
                parentId.toHexString(), log.getId(),
                new TimeLogRequest("ignored", "ignored", 60, "Updated", null, "2026-11-18"),
                "user-1"));

        verify(timeLogAuditRepository).save(any());
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testUpdateTimeLog_IssuePersistenceFailurePropagatesAfterAuditSave() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(timeLogAuditRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new IllegalStateException("issue persistence failed"))
                .when(issueRepository).save(any(Issue.class));

        assertThrows(IllegalStateException.class, () -> issueService.updateTimeLog(
                parentId.toHexString(), log.getId(),
                new TimeLogRequest("ignored", "ignored", 60, "Updated", null, "2026-11-18"),
                "user-1"));

        verify(timeLogAuditRepository).save(any());
        verify(issueRepository).save(any(Issue.class));
    }

    @Test
    void testUpdateTimeLog_UnauthorizedActorDenied() {
        ObjectId projectId = new ObjectId();
        ObjectId memberId = new ObjectId();
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(memberId.toHexString()));
        User member = new User();
        member.setId(memberId);
        member.setRole("MEMBER");
        parentIssue.setProjectId(projectId.toHexString());
        parentIssue.getTimeLogs().add(log);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(memberId)).thenReturn(Optional.of(member));

        assertThrows(SecurityException.class, () -> issueService.updateTimeLog(
                parentId.toHexString(), log.getId(),
                new TimeLogRequest("ignored", "ignored", 60, "Attempt", null),
                memberId.toHexString()));
        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testUpdateTimeLog_RejectsBlankDescriptionAndDoesNotSave() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(IllegalArgumentException.class, () -> issueService.updateTimeLog(
                parentId.toHexString(), log.getId(),
                timeLogRequest(60, null, null, " "), "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testUpdateTimeLog_AssigneeCannotModifyAnotherUsersLog() {
        TimeLog log = new TimeLog("another-user", "Other", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(SecurityException.class, () -> issueService.updateTimeLog(
                parentId.toHexString(), log.getId(),
                new TimeLogRequest("ignored", "ignored", 60, "Updated", null),
                "user-1"));
        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testUpdateTimeLog_ZeroAndNegativeDurationRejected() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        for (int duration : List.of(0, -1)) {
            assertThrows(IllegalArgumentException.class, () -> issueService.updateTimeLog(
                    parentId.toHexString(), log.getId(),
                    new TimeLogRequest("ignored", "ignored", duration, "Invalid", null),
                    "user-1"));
        }

        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testUpdateTimeLog_FutureAndMalformedWorkDateRejected() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        for (String workDate : List.of(
                java.time.LocalDate.now().plusDays(1).toString(),
                "2026-02-31")) {
            assertThrows(IllegalArgumentException.class, () -> issueService.updateTimeLog(
                    parentId.toHexString(), log.getId(),
                    new TimeLogRequest("ignored", "ignored", 60, "Invalid date", null, workDate),
                    "user-1"));
        }

        verify(issueRepository, never()).save(any(Issue.class));
        verify(timeLogAuditRepository, never()).save(any());
    }

    @Test
    void testDeleteTimeLog_Success_AdjustsTimeSpent() {
        TimeLog log = new TimeLog("user-1", "John", 90, "Initial task");
        TimeLog retainedLog = new TimeLog("user-2", "Jane", 30, "Retained task");
        parentIssue.getTimeLogs().add(log);
        parentIssue.getTimeLogs().add(retainedLog);
        parentIssue.setTimeSpentMinutes(900);
        parentIssue.setRemainingEstimateMinutes(200);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(timeLogAuditRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Issue updated = issueService.deleteTimeLog(parentId.toHexString(), log.getId(), "user-1");

        assertEquals(30, updated.getTimeSpentMinutes());
        assertEquals(200, updated.getRemainingEstimateMinutes());
        assertEquals(List.of(retainedLog), updated.getTimeLogs());

        ArgumentCaptor<com.example.jira.model.TimeLogAudit> auditCaptor =
                ArgumentCaptor.forClass(com.example.jira.model.TimeLogAudit.class);
        InOrder inOrder = inOrder(timeLogAuditRepository, issueRepository);
        inOrder.verify(timeLogAuditRepository).save(auditCaptor.capture());
        inOrder.verify(issueRepository).save(any(Issue.class));
        com.example.jira.model.TimeLogAudit audit = auditCaptor.getValue();
        assertEquals("DELETE", audit.getAction());
        assertEquals("user-1", audit.getUserId());
        assertEquals(90, audit.getPreviousTimeSpentMinutes());
        assertEquals("Initial task", audit.getPreviousDescription());
        assertNull(audit.getNewTimeSpentMinutes());
        assertNotNull(audit.getTimestamp());
    }

    @Test
    void testDeleteTimeLog_AuditPersistenceFailurePreventsIssueSave() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        doThrow(new IllegalStateException("audit persistence failed"))
                .when(timeLogAuditRepository).save(any());

        assertThrows(IllegalStateException.class, () -> issueService.deleteTimeLog(
                parentId.toHexString(), log.getId(), "user-1"));

        verify(timeLogAuditRepository).save(any());
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testDeleteTimeLog_IssuePersistenceFailurePropagatesAfterAuditSave() {
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.getTimeLogs().add(log);
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(timeLogAuditRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new IllegalStateException("issue persistence failed"))
                .when(issueRepository).save(any(Issue.class));

        assertThrows(IllegalStateException.class, () -> issueService.deleteTimeLog(
                parentId.toHexString(), log.getId(), "user-1"));

        verify(timeLogAuditRepository).save(any());
        verify(issueRepository).save(any(Issue.class));
    }

    @Test
    void testDeleteTimeLog_ProjectManagerAllowed() {
        ObjectId projectId = new ObjectId();
        ObjectId managerObjectId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(managerObjectId.toHexString()));
        User manager = new User();
        manager.setId(managerObjectId);
        manager.setRole("ADMIN");
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        parentIssue.setProjectId(projectId.toHexString());
        parentIssue.getTimeLogs().add(log);
        parentIssue.setTimeSpentMinutes(30);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(managerObjectId)).thenReturn(Optional.of(manager));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue result = issueService.deleteTimeLog(
                parentId.toHexString(), log.getId(), managerObjectId.toHexString());

        assertTrue(result.getTimeLogs().isEmpty());
        assertEquals(0, result.getTimeSpentMinutes());
    }

    @Test
    void testDeleteTimeLog_ReporterDenied() {
        ObjectId projectId = new ObjectId();
        ObjectId reporterObjectId = new ObjectId();
        User reporter = new User();
        TimeLog log = new TimeLog("user-1", "John", 30, "Work", "2026-11-18");
        Project project = new Project();
        project.setId(projectId);
        parentIssue.setProjectId(projectId.toHexString());
        parentIssue.setReporterId(reporterObjectId.toHexString());
        reporter.setId(reporterObjectId);
        parentIssue.getTimeLogs().add(log);
        parentIssue.setTimeSpentMinutes(30);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(reporterObjectId)).thenReturn(Optional.of(reporter));

        assertThrows(SecurityException.class, () -> issueService.deleteTimeLog(
                parentId.toHexString(), log.getId(), reporterObjectId.toHexString()));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testUpdateEstimate_Success() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue updated = issueService.updateEstimate(parentId.toHexString(), 300, 240, "user-1");

        assertEquals(300, updated.getOriginalEstimateMinutes());
        assertEquals(240, updated.getRemainingEstimateMinutes());
    }

    @Test
    void testUpdateEstimate_Negative_Throws() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(IllegalArgumentException.class,
                () -> issueService.updateEstimate(parentId.toHexString(), -10, 100, "user-1"));
    }

    @Test
    void testUpdateEstimate_RequiresIssueAssigneeOrProjectAdmin() {
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));

        assertThrows(SecurityException.class,
                () -> issueService.updateEstimate(parentId.toHexString(), 240, 180, "other-user"));
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void testUpdateEstimate_OnlyOriginalEstimate_MatchesRemaining() {
        parentIssue.setTimeSpentMinutes(0);
        parentIssue.setRemainingEstimateMinutes(0);

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue updated = issueService.updateEstimate(parentId.toHexString(), 240, null, "user-1");

        assertEquals(240, updated.getOriginalEstimateMinutes());
        assertEquals(240, updated.getRemainingEstimateMinutes());
    }

    @Test
    void testCreateIssue_WithEstimate_SetsRemainingEstimate() {
        Issue newIssue = new Issue();
        newIssue.setTitle("Estimate Task");
        newIssue.setType("TASK");
        newIssue.setProjectId("proj-1");
        newIssue.setOriginalEstimateMinutes(180);
        newIssue.setRemainingEstimateMinutes(0);

        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue created = issueService.createIssue(newIssue);

        assertEquals(180, created.getOriginalEstimateMinutes());
        assertEquals(180, created.getRemainingEstimateMinutes());
    }

    @Test
    void testCreateIssue_TriggersBroadcast() {
        Issue newIssue = new Issue();
        newIssue.setTitle("Broadcast Task");
        newIssue.setType("TASK");
        newIssue.setProjectId("proj-1");

        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue created = issueService.createIssue(newIssue);
        assertNotNull(created);
        verify(broadcastService).broadcastIssueCreated(created);
    }

    @Test
    void testDeleteIssue_TriggersBroadcast() {
        ObjectId issueId = new ObjectId();
        Issue issue = new Issue();
        issue.setId(issueId);
        issue.setTitle("Task to delete");
        issue.setProjectId("proj-1");

        when(issueRepository.findById(issueId)).thenReturn(Optional.of(issue));
        when(issueRepository.findByParentIssueId(issueId.toHexString())).thenReturn(Collections.emptyList());

        issueService.deleteIssue(issueId.toHexString());

        verify(issueRepository).deleteById(issueId);
        verify(broadcastService).broadcastIssueDeleted("proj-1", issueId.toHexString());
    }

    @Test
    void testCreateIssue_WithAssignee_TriggersNotification() {
        Issue newIssue = new Issue();
        newIssue.setTitle("Assigned Task");
        newIssue.setType("TASK");
        newIssue.setProjectId("proj-1");
        newIssue.setAssigneeId("user-assignee");
        newIssue.setReporterId("user-reporter");

        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue created = issueService.createIssue(newIssue, "user-reporter");
        assertNotNull(created);

        verify(notificationService).notify(
                eq("user-assignee"),
                eq("user-reporter"),
                eq("ISSUE_ASSIGNED"),
                contains("Assigned Task"),
                any(),
                eq("proj-1")
        );
    }

    @Test
    void testUpdateIssue_StatusChanged_TriggersNotification() {
        ObjectId issueId = new ObjectId();
        Issue existing = new Issue();
        existing.setId(issueId);
        existing.setTitle("Task status update");
        existing.setType("TASK");
        existing.setStatus("TODO");
        existing.setProjectId("proj-1");
        existing.setAssigneeId("user-assignee");
        existing.setReporterId("user-reporter");

        when(issueRepository.findById(issueId)).thenReturn(Optional.of(existing));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setStatus("IN_PROGRESS");

        Issue saved = issueService.updateIssue(issueId.toHexString(), update, "user-actor");
        assertNotNull(saved);

        verify(notificationService).notify(
                eq("user-assignee"),
                eq("user-actor"),
                eq("ISSUE_STATUS_CHANGED"),
                contains("IN_PROGRESS"),
                eq(issueId.toHexString()),
                eq("proj-1")
        );
    }

    @Test
    void testUpdateIssue_CommentAdded_TriggersNotification() {
        ObjectId issueId = new ObjectId();
        Issue existing = new Issue();
        existing.setId(issueId);
        existing.setTitle("Task comment update");
        existing.setType("TASK");
        existing.setStatus("TODO");
        existing.setProjectId("proj-1");
        existing.setAssigneeId("user-assignee");
        existing.setComments(new ArrayList<>());

        when(issueRepository.findById(issueId)).thenReturn(Optional.of(existing));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setComments(List.of("Alice: Hey please review this"));

        Issue saved = issueService.updateIssue(issueId.toHexString(), update, "user-actor");
        assertNotNull(saved);

        verify(notificationService).notify(
                eq("user-assignee"),
                eq("user-actor"),
                eq("ISSUE_COMMENTED"),
                contains("Task comment update"),
                eq(issueId.toHexString()),
                eq("proj-1")
        );
    }

    // ==========================================
    // FIX 2: DIRECT TRANSITION TO DONE TESTS
    // ==========================================
    @Test
    void testDirectTransitionToDone_BlockedByIncompleteDependency_Throws() {
        ObjectId blockedTaskId = new ObjectId();
        Issue blockedTask = new Issue();
        blockedTask.setId(blockedTaskId);
        blockedTask.setTitle("Direct Done Task");
        blockedTask.setStatus("TODO");
        blockedTask.setProjectId("proj-1");
        blockedTask.setDependencyIssueIds(List.of(depId.toHexString()));

        when(issueRepository.findById(blockedTaskId)).thenReturn(Optional.of(blockedTask));
        when(issueRepository.findById(depId)).thenReturn(Optional.of(dependencyIssue)); // dependencyIssue status is TODO

        Issue update = new Issue();
        update.setStatus("DONE");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> issueService.updateIssue(blockedTaskId.toHexString(), update));
        assertTrue(ex.getMessage().contains("Cannot complete this task"));
        assertTrue(ex.getMessage().contains("is not completed"));
    }

    // ==========================================
    // FIX 3: SPRINT CASCADE TESTS
    // ==========================================
    @Test
    void testParentSprintChange_UpdatesExistingSubtasks() {
        parentIssue.setSprintId("sprint-1");

        Issue subtask1 = new Issue();
        subtask1.setId(new ObjectId());
        subtask1.setTitle("Subtask 1");
        subtask1.setType("SUBTASK");
        subtask1.setProjectId("proj-1");
        subtask1.setParentIssueId(parentId.toHexString());
        subtask1.setSprintId("sprint-1");

        Issue subtask2 = new Issue();
        subtask2.setId(new ObjectId());
        subtask2.setTitle("Subtask 2");
        subtask2.setType("SUBTASK");
        subtask2.setProjectId("proj-1");
        subtask2.setParentIssueId(parentId.toHexString());
        subtask2.setSprintId("sprint-1");

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask1, subtask2));

        Issue update = new Issue();
        update.setSprintId("sprint-2");

        Issue updatedParent = issueService.updateIssue(parentId.toHexString(), update);

        assertEquals("sprint-2", updatedParent.getSprintId());
        assertEquals("sprint-2", subtask1.getSprintId());
        assertEquals("sprint-2", subtask2.getSprintId());
        assertEquals("proj-1", subtask1.getProjectId());
        assertEquals("proj-1", subtask2.getProjectId());
        assertEquals(parentId.toHexString(), subtask1.getParentIssueId());
        assertEquals(parentId.toHexString(), subtask2.getParentIssueId());

        verify(issueRepository).save(subtask1);
        verify(issueRepository).save(subtask2);
        verify(broadcastService).broadcastIssueUpdated(subtask1);
        verify(broadcastService).broadcastIssueUpdated(subtask2);
    }

    @Test
    void testParentSprintChange_ToNull_UpdatesExistingSubtasks() {
        parentIssue.setSprintId("sprint-1");

        Issue subtask = new Issue();
        subtask.setId(new ObjectId());
        subtask.setTitle("Subtask 1");
        subtask.setType("SUBTASK");
        subtask.setProjectId("proj-1");
        subtask.setParentIssueId(parentId.toHexString());
        subtask.setSprintId("sprint-1");

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask));

        Issue update = new Issue();
        update.setSprintId(""); // setting to empty string clears sprint to null

        Issue updatedParent = issueService.updateIssue(parentId.toHexString(), update);

        assertNull(updatedParent.getSprintId());
        assertNull(subtask.getSprintId());
        verify(issueRepository).save(subtask);
    }

    // ==========================================
    // FIX 1: TASK UNBLOCKED NOTIFICATION TESTS
    // ==========================================
    @Test
    void testBlockingTaskCompletion_NotifiesMultipleDependentTasks() {
        // Blocker task A transitioning TODO -> DONE
        ObjectId blockerId = new ObjectId();
        Issue blocker = new Issue();
        blocker.setId(blockerId);
        blocker.setKey("TASK-A");
        blocker.setTitle("Blocker Task A");
        blocker.setStatus("TODO");
        blocker.setProjectId("proj-1");

        // Dependent task B
        ObjectId depBId = new ObjectId();
        Issue depB = new Issue();
        depB.setId(depBId);
        depB.setKey("TASK-B");
        depB.setTitle("Dependent Task B");
        depB.setStatus("TODO");
        depB.setProjectId("proj-1");
        depB.setAssigneeId("user-assignee-b");
        depB.setReporterId("user-reporter-b");
        depB.setDependencyIssueIds(List.of(blockerId.toHexString()));

        // Dependent task C
        ObjectId depCId = new ObjectId();
        Issue depC = new Issue();
        depC.setId(depCId);
        depC.setKey("TASK-C");
        depC.setTitle("Dependent Task C");
        depC.setStatus("TODO");
        depC.setProjectId("proj-1");
        depC.setAssigneeId("user-assignee-c");
        depC.setReporterId("user-reporter-c");
        depC.setDependencyIssueIds(List.of(blockerId.toHexString()));

        when(issueRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(issueRepository.findByParentIssueId(blockerId.toHexString())).thenReturn(Collections.emptyList());
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByDependencyIssueIdsContaining(blockerId.toHexString()))
                .thenReturn(List.of(depB, depC));

        Issue update = new Issue();
        update.setStatus("DONE");

        issueService.updateIssue(blockerId.toHexString(), update, "user-actor");

        // Verify task B assignee and reporter received TASK_UNBLOCKED
        verify(notificationService).notify(
                eq("user-assignee-b"),
                eq("user-actor"),
                eq("TASK_UNBLOCKED"),
                contains("TASK-A"),
                eq(depBId.toHexString()),
                eq("proj-1")
        );
        verify(notificationService).notify(
                eq("user-reporter-b"),
                eq("user-actor"),
                eq("TASK_UNBLOCKED"),
                contains("TASK-A"),
                eq(depBId.toHexString()),
                eq("proj-1")
        );

        // Verify task C assignee and reporter received TASK_UNBLOCKED
        verify(notificationService).notify(
                eq("user-assignee-c"),
                eq("user-actor"),
                eq("TASK_UNBLOCKED"),
                contains("TASK-A"),
                eq(depCId.toHexString()),
                eq("proj-1")
        );
        verify(notificationService).notify(
                eq("user-reporter-c"),
                eq("user-actor"),
                eq("TASK_UNBLOCKED"),
                contains("TASK-A"),
                eq(depCId.toHexString()),
                eq("proj-1")
        );
    }

    @Test
    void testBlockingTaskCompletion_DoesNotNotifyWhenAnotherBlockerIsIncomplete() {
        // Blocker task A transitioning TODO -> DONE
        ObjectId blockerAId = new ObjectId();
        Issue blockerA = new Issue();
        blockerA.setId(blockerAId);
        blockerA.setKey("TASK-A");
        blockerA.setTitle("Blocker Task A");
        blockerA.setStatus("TODO");
        blockerA.setProjectId("proj-1");

        // Another blocker task D which is still in TODO
        ObjectId blockerDId = new ObjectId();
        Issue blockerD = new Issue();
        blockerD.setId(blockerDId);
        blockerD.setKey("TASK-D");
        blockerD.setTitle("Blocker Task D");
        blockerD.setStatus("TODO");
        blockerD.setProjectId("proj-1");

        // Dependent task B depends on BOTH A and D
        ObjectId depBId = new ObjectId();
        Issue depB = new Issue();
        depB.setId(depBId);
        depB.setKey("TASK-B");
        depB.setTitle("Dependent Task B");
        depB.setStatus("TODO");
        depB.setProjectId("proj-1");
        depB.setAssigneeId("user-assignee-b");
        depB.setDependencyIssueIds(List.of(blockerAId.toHexString(), blockerDId.toHexString()));

        when(issueRepository.findById(blockerAId)).thenReturn(Optional.of(blockerA));
        when(issueRepository.findByParentIssueId(blockerAId.toHexString())).thenReturn(Collections.emptyList());
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByDependencyIssueIdsContaining(blockerAId.toHexString()))
                .thenReturn(List.of(depB));
        when(issueRepository.findById(blockerDId)).thenReturn(Optional.of(blockerD));

        Issue update = new Issue();
        update.setStatus("DONE");

        issueService.updateIssue(blockerAId.toHexString(), update, "user-actor");

        // Since blocker D is still in TODO, no TASK_UNBLOCKED notification must be sent
        verify(notificationService, never()).notify(
                any(),
                any(),
                eq("TASK_UNBLOCKED"),
                any(),
                any(),
                any()
        );
    }

    @Test
    void testBlockingTaskCompletion_DoesNotDuplicateNotificationIfAssigneeAndReporterAreSame() {
        // Blocker task A transitioning TODO -> DONE
        ObjectId blockerId = new ObjectId();
        Issue blocker = new Issue();
        blocker.setId(blockerId);
        blocker.setKey("TASK-A");
        blocker.setTitle("Blocker Task A");
        blocker.setStatus("TODO");
        blocker.setProjectId("proj-1");

        // Dependent task B where Assignee == Reporter
        ObjectId depBId = new ObjectId();
        Issue depB = new Issue();
        depB.setId(depBId);
        depB.setKey("TASK-B");
        depB.setTitle("Dependent Task B");
        depB.setStatus("TODO");
        depB.setProjectId("proj-1");
        depB.setAssigneeId("single-user");
        depB.setReporterId("single-user"); // Same user
        depB.setDependencyIssueIds(List.of(blockerId.toHexString()));

        when(issueRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(issueRepository.findByParentIssueId(blockerId.toHexString())).thenReturn(Collections.emptyList());
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByDependencyIssueIdsContaining(blockerId.toHexString()))
                .thenReturn(List.of(depB));

        Issue update = new Issue();
        update.setStatus("DONE");

        issueService.updateIssue(blockerId.toHexString(), update, "user-actor");

        // Verify "single-user" receives TASK_UNBLOCKED notification EXACTLY ONCE
        verify(notificationService, times(1)).notify(
                eq("single-user"),
                eq("user-actor"),
                eq("TASK_UNBLOCKED"),
                contains("TASK-A"),
                eq(depBId.toHexString()),
                eq("proj-1")
        );
    }

    @Test
    void testBlockingTaskCompletion_DoesNotNotifyAlreadyDoneDependent() {
        ObjectId blockerId = new ObjectId();
        Issue blocker = new Issue();
        blocker.setId(blockerId);
        blocker.setKey("TASK-A");
        blocker.setStatus("TODO");
        blocker.setProjectId("proj-1");

        Issue completedDependent = new Issue();
        completedDependent.setId(new ObjectId());
        completedDependent.setStatus("DONE");
        completedDependent.setProjectId("proj-1");
        completedDependent.setAssigneeId("user-assignee");
        completedDependent.setDependencyIssueIds(List.of(blockerId.toHexString()));

        when(issueRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(issueRepository.findByParentIssueId(blockerId.toHexString())).thenReturn(Collections.emptyList());
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByDependencyIssueIdsContaining(blockerId.toHexString()))
                .thenReturn(List.of(completedDependent));

        Issue update = new Issue();
        update.setStatus("DONE");

        issueService.updateIssue(blockerId.toHexString(), update, "user-actor");

        verify(notificationService, never()).notify(
                any(),
                any(),
                eq("TASK_UNBLOCKED"),
                any(),
                any(),
                any()
        );
    }

    @Test
    void testBlockingTaskCompletion_LogsAndSkipsNotificationWhenBlockerLookupFails() {
        ObjectId blockerId = new ObjectId();
        ObjectId missingBlockerId = new ObjectId();
        Issue blocker = new Issue();
        blocker.setId(blockerId);
        blocker.setStatus("TODO");
        blocker.setProjectId("proj-1");

        Issue dependent = new Issue();
        dependent.setId(new ObjectId());
        dependent.setStatus("TODO");
        dependent.setProjectId("proj-1");
        dependent.setAssigneeId("user-assignee");
        dependent.setDependencyIssueIds(List.of(blockerId.toHexString(), missingBlockerId.toHexString()));

        when(issueRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(issueRepository.findByParentIssueId(blockerId.toHexString())).thenReturn(Collections.emptyList());
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByDependencyIssueIdsContaining(blockerId.toHexString()))
                .thenReturn(List.of(dependent));
        when(issueRepository.findById(missingBlockerId)).thenThrow(new IllegalStateException("lookup failed"));

        Issue update = new Issue();
        update.setStatus("DONE");

        assertDoesNotThrow(() -> issueService.updateIssue(blockerId.toHexString(), update, "user-actor"));
        verify(notificationService, never()).notify(
                any(),
                any(),
                eq("TASK_UNBLOCKED"),
                any(),
                any(),
                any()
        );
    }

    @Test
    void testSubtaskSprintUpdate_UsesParentSprintAndPreservesHierarchy() {
        parentIssue.setSprintId("parent-sprint");
        Issue subtask = new Issue();
        subtask.setId(subtaskId);
        subtask.setType("SUBTASK");
        subtask.setProjectId("proj-1");
        subtask.setParentIssueId(parentId.toHexString());
        subtask.setSprintId("parent-sprint");

        when(issueRepository.findById(subtaskId)).thenReturn(Optional.of(subtask));
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parentIssue));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setSprintId("independent-sprint");

        Issue result = issueService.updateIssue(subtaskId.toHexString(), update);

        assertEquals("parent-sprint", result.getSprintId());
        assertEquals("proj-1", result.getProjectId());
        assertEquals(parentId.toHexString(), result.getParentIssueId());
        verify(issueRepository, never()).findByParentIssueId(subtaskId.toHexString());
    }
}
