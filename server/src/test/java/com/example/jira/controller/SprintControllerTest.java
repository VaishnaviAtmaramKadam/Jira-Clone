package com.example.jira.controller;

import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.Sprint;
import com.example.jira.model.TimeLog;
import com.example.jira.model.User;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.SprintRepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.JwtService;
import com.example.jira.service.NotificationService;
import com.example.jira.service.WebSocketBroadcastService;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SprintControllerTest {

    @Mock
    private SprintRepository sprintRepository;

    @Mock
    private IssueRepository issueRepository;

    @Mock
    private Projectrepository projectRepository;

    @Mock
    private WebSocketBroadcastService broadcastService;

    @Mock
    private JwtService jwtService;

    @Mock
    private UserRepository userRepository;

    private SprintController sprintController;
    private ObjectId projectId;
    private ObjectId memberId;
    private Project project;

    @BeforeEach
    void setUp() {
        sprintController = new SprintController(
                sprintRepository, issueRepository, projectRepository, broadcastService, jwtService, userRepository);
        projectId = new ObjectId();
        memberId = new ObjectId();
        project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(memberId.toHexString()));
        User member = new User();
        member.setId(memberId);
        member.setRole("MEMBER");
        lenient().when(jwtService.validateToken("valid")).thenReturn(true);
        lenient().when(jwtService.extractUserId("valid")).thenReturn(memberId.toHexString());
        lenient().when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        lenient().when(userRepository.findById(memberId)).thenReturn(Optional.of(member));
    }

    @Test
    void addIssueToSprintEndpoint_ParentAssignmentAlsoUpdatesSubtasks() {
        ObjectId sprintId = new ObjectId();
        ObjectId parentId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        sprint.setProjectId(projectId.toHexString());

        Issue parent = new Issue();
        parent.setId(parentId);
        parent.setType("TASK");
        parent.setProjectId(projectId.toHexString());

        Issue subtask = new Issue();
        subtask.setId(new ObjectId());
        subtask.setType("SUBTASK");
        subtask.setProjectId(projectId.toHexString());
        subtask.setParentIssueId(parentId.toHexString());

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parent));
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue result = sprintController.addIssueToSprint(
                sprintId.toHexString(), parentId.toHexString(), "Bearer valid");

        assertEquals(sprintId.toHexString(), result.getSprintId());
        assertEquals(sprintId.toHexString(), subtask.getSprintId());
        assertEquals(projectId.toHexString(), subtask.getProjectId());
        assertEquals(parentId.toHexString(), subtask.getParentIssueId());
        verify(issueRepository).save(parent);
        verify(issueRepository).save(subtask);
        verify(broadcastService).broadcastIssueUpdated(parent);
        verify(broadcastService).broadcastIssueUpdated(subtask);
        verify(broadcastService).broadcastSprintUpdated(sprint);
    }

    @Test
    void createSprintEndpoint_BroadcastsOnlyAfterCommit() {
        Sprint sprint = new Sprint();
        sprint.setId(new ObjectId());
        sprint.setProjectId(projectId.toHexString());
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();

        try {
            Sprint saved = sprintController.createSprint(sprint, "Bearer valid");
            assertEquals("PLANNED", saved.getStatus());
            assertNull(saved.getObjectId());
            verifyNoInteractions(broadcastService);

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(synchronization -> synchronization.afterCommit());

            verify(broadcastService).broadcastSprintCreated(saved);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void createSprintEndpoint_RejectsUnauthorizedMemberWithoutSavingOrBroadcasting() {
        project.setMemberIds(List.of());
        Sprint sprint = new Sprint();
        sprint.setProjectId(projectId.toHexString());

        assertThrows(ResponseStatusException.class,
                () -> sprintController.createSprint(sprint, "Bearer valid"));

        verify(sprintRepository, never()).save(any(Sprint.class));
        verifyNoInteractions(broadcastService);
    }

    @Test
    void addIssueToSprintEndpoint_RejectsIndependentSubtaskSprintChange() {
        ObjectId sprintId = new ObjectId();
        ObjectId subtaskId = new ObjectId();
        ObjectId parentId = new ObjectId();
        Sprint requestedSprint = new Sprint();
        requestedSprint.setId(sprintId);
        requestedSprint.setProjectId(projectId.toHexString());

        Issue parent = new Issue();
        parent.setId(parentId);
        parent.setSprintId("parent-sprint");
        parent.setProjectId(projectId.toHexString());

        Issue subtask = new Issue();
        subtask.setId(subtaskId);
        subtask.setType("SUBTASK");
        subtask.setProjectId(projectId.toHexString());
        subtask.setParentIssueId(parentId.toHexString());
        subtask.setSprintId("parent-sprint");

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(requestedSprint));
        when(issueRepository.findById(subtaskId)).thenReturn(Optional.of(subtask));
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parent));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> sprintController.addIssueToSprint(
                        sprintId.toHexString(), subtaskId.toHexString(), "Bearer valid")
        );

        assertEquals(400, exception.getStatusCode().value());
        assertEquals("parent-sprint", subtask.getSprintId());
        assertEquals(projectId.toHexString(), subtask.getProjectId());
        assertEquals(parentId.toHexString(), subtask.getParentIssueId());
        verify(issueRepository, never()).save(any(Issue.class));
    }

    @Test
    void sprintTimeTrackingEndpoint_ReturnsZeroForEmptySprint() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of());

        var result = sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid");

        assertEquals(sprintId.toHexString(), result.getSprintId());
        assertEquals(0, result.getTotalLoggedMinutes());
    }

    @Test
    void sprintTimeTrackingEndpoint_SumsLogsAcrossMultipleIssues() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);

        Issue firstIssue = issueWithLogs(45, 30);
        Issue secondIssue = issueWithLogs(15);
        firstIssue.setTimeSpentMinutes(900);
        secondIssue.setTimeSpentMinutes(700);

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findBySprintId(sprintId.toHexString()))
                .thenReturn(List.of(firstIssue, secondIssue));

        var result = sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid");

        assertEquals(90, result.getTotalLoggedMinutes());
    }

    @Test
    void sprintTimeTrackingEndpoint_IncludesSubtaskLogsInSprint() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);

        Issue subtask = issueWithLogs(20, 25);
        subtask.setType("SUBTASK");
        subtask.setSprintId(sprintId.toHexString());

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of(subtask));

        var result = sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid");

        assertEquals(45, result.getTotalLoggedMinutes());
    }

    @Test
    void sprintTimeTrackingEndpoint_CountsEachIssueOnlyOnce() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);

        Issue issue = issueWithLogs(10, 15);
        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of(issue, issue));

        var result = sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid");

        assertEquals(25, result.getTotalLoggedMinutes());
    }

    @Test
    void sprintTimeTrackingEndpoint_RequiresValidJwt() {
        ObjectId sprintId = new ObjectId();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> sprintController.getSprintTimeTracking(sprintId.toHexString(), null));

        assertEquals(401, exception.getStatusCode().value());
        verifyNoInteractions(sprintRepository, issueRepository);
    }

    @Test
    void sprintTimeTrackingEndpoint_RejectsDeletedUser() {
        ObjectId sprintId = new ObjectId();
        when(userRepository.findById(memberId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid"));

        assertEquals(401, exception.getStatusCode().value());
        verifyNoInteractions(sprintRepository, issueRepository);
    }

    @Test
    void sprintTimeTrackingEndpoint_RejectsNonProjectMember() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);
        project.setMemberIds(List.of());

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid"));

        assertEquals(403, exception.getStatusCode().value());
        verifyNoInteractions(issueRepository);
    }

    @Test
    void sprintTimeTrackingEndpoint_CountsDuplicateTimeLogIdsOnlyOnce() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);
        Issue issue = issueWithLogs(10);
        TimeLog duplicate = new TimeLog("user-1", "User", 15, "Duplicate");
        duplicate.setId(issue.getTimeLogs().get(0).getId());
        issue.getTimeLogs().add(duplicate);

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of(issue));

        var result = sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid");

        assertEquals(10, result.getTotalLoggedMinutes());
    }

    @Test
    void sprintTimeTrackingEndpoint_ReportsOverflow() {
        ObjectId sprintId = new ObjectId();
        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        allowProjectRead(sprint);
        Issue issue = issueWithLogs(Integer.MAX_VALUE, 1);

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of(issue));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> sprintController.getSprintTimeTracking(sprintId.toHexString(), "Bearer valid"));

        assertEquals(500, exception.getStatusCode().value());
    }


    @Test
    void startSprint_NotifiesProjectParticipantsAndIssueAssignees() {
        NotificationService notifications = mock(NotificationService.class);
        SprintController controller = new SprintController(
                sprintRepository, issueRepository, projectRepository, broadcastService,
                jwtService, userRepository, null, notifications);

        ObjectId sprintId = new ObjectId();
        ObjectId ownerId = new ObjectId();
        ObjectId assigneeId = new ObjectId();
        project.setOwnerId(ownerId.toHexString());
        project.setProjectManagerId(memberId.toHexString());

        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        sprint.setProjectId(projectId.toHexString());
        sprint.setName("Release Sprint");

        Issue issue = new Issue();
        issue.setId(new ObjectId());
        issue.setAssigneeId(assigneeId.toHexString());

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of(issue));

        Sprint result = controller.startSprint(sprintId.toHexString(), "Bearer valid");

        assertEquals("ACTIVE", result.getStatus());
        verify(notifications).notify(eq(ownerId.toHexString()), eq(memberId.toHexString()),
                eq("SPRINT_STARTED"), contains("Release Sprint"), isNull(), eq(projectId.toHexString()));
        verify(notifications).notify(eq(memberId.toHexString()), eq(memberId.toHexString()),
                eq("SPRINT_STARTED"), contains("Release Sprint"), isNull(), eq(projectId.toHexString()));
        verify(notifications).notify(eq(assigneeId.toHexString()), eq(memberId.toHexString()),
                eq("SPRINT_STARTED"), contains("Release Sprint"), isNull(), eq(projectId.toHexString()));
    }

    @Test
    void completeSprint_NotifiesProjectParticipants() {
        NotificationService notifications = mock(NotificationService.class);
        SprintController controller = new SprintController(
                sprintRepository, issueRepository, projectRepository, broadcastService,
                jwtService, userRepository, null, notifications);

        ObjectId sprintId = new ObjectId();
        ObjectId ownerId = new ObjectId();
        project.setOwnerId(ownerId.toHexString());

        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        sprint.setProjectId(projectId.toHexString());
        sprint.setName("Release Sprint");
        sprint.setStatus("ACTIVE");

        when(sprintRepository.findById(sprintId)).thenReturn(Optional.of(sprint));
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findBySprintId(sprintId.toHexString())).thenReturn(List.of());

        Sprint result = controller.completeSprint(sprintId.toHexString(), "Bearer valid");

        assertEquals("COMPLETED", result.getStatus());
        verify(notifications).notify(eq(ownerId.toHexString()), eq(memberId.toHexString()),
                eq("SPRINT_COMPLETED"), contains("Release Sprint"), isNull(), eq(projectId.toHexString()));
    }

    private void allowProjectRead(Sprint sprint) {
        sprint.setProjectId(projectId.toHexString());
    }

    private Issue issueWithLogs(int... durations) {
        Issue issue = new Issue();
        issue.setId(new ObjectId());
        for (int duration : durations) {
            issue.getTimeLogs().add(new TimeLog("user-1", "User", duration, "Work"));
        }
        return issue;
    }
}
